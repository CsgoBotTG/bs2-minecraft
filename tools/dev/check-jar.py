"""Check the mod artifact before upload. Run from the repository with Python 3.10+."""
import json
from pathlib import Path
import re
import sys
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[2]
RESOURCES = ROOT / 'mod/src/main/resources'
GENERATED = {'META-INF/MANIFEST.MF', 'META-INF/neoforge.mods.toml'}


def unique(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError(f'duplicate translation key: {key}')
        result[key] = value
    return result


def placeholders(message):
    # Ignore literal %% and allow the same arguments to be reordered using %2$s.
    order = 0
    used = []
    for match in re.finditer(r'%%|%(?:(\d+)\$)?s', message):
        if match[0] == '%%':
            continue
        if match[1] is None:
            order += 1
        used.append(int(match[1]) if match[1] else order)
    return sorted(used)


def check(jar):
    resources = {p.relative_to(RESOURCES).as_posix(): p for p in RESOURCES.rglob('*') if p.is_file()}
    expected = set(resources) | GENERATED | {'dev/bs2mc/Bs2Mc.class'}
    with ZipFile(jar) as archive:
        files = [item.filename for item in archive.infolist() if not item.is_dir()]
        if len(files) != len(set(files)):
            raise ValueError('duplicate archive entry')
        missing = expected.difference(files)
        if missing:
            raise ValueError(f'missing entries: {sorted(missing)}')
        for name in files:
            if name in GENERATED:
                continue
            if name.startswith('dev/bs2mc/') and name.endswith('.class') and '..' not in name:
                continue
            if name not in resources:
                raise ValueError(f'unexpected file outside mod resources: {name}')
            lower = '/' + name.lower()
            if lower.endswith(('.vox', '.rvdata2', '.rgss3a', '.schem', '.schematic')) or any(
                part in lower for part in ('/gamedata/', '/vendor/', '/bs2mc-maps/', '/textures/block/vox/')
            ):
                raise ValueError(f'game or generated map file: {name}')
            if archive.read(name) != resources[name].read_bytes():
                raise ValueError(f'packaged resource differs from source: {name}')

        def lang(code):
            return json.loads(archive.read(f'assets/bs2mc/lang/{code}.json'), object_pairs_hook=unique)

        en, ru = lang('en_us'), lang('ru_ru')
        if en.keys() != ru.keys():
            raise ValueError(f'translation keys differ: {sorted(en.keys() ^ ru.keys())}')
        for key in en:
            if placeholders(en[key]) != placeholders(ru[key]):
                raise ValueError(f'translation arguments differ: {key}')
        print(f'{jar.name}: checked {len(resources)} resources and {len(en)} translation pairs')


if __name__ == '__main__':
    targets = [Path(arg) for arg in sys.argv[1:]] or sorted((ROOT / 'mod/build/libs').glob('*.jar'))
    if not targets:
        sys.exit('No JAR files found. Build the mod first.')
    for target in targets:
        check(target)
