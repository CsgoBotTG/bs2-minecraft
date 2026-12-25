#!/usr/bin/env python3
"""Exercise shared progress and local effects with two local NeoForge development clients."""
import argparse
import ctypes
import os
import re
import shutil
import signal
import socket
import subprocess as sp
import tempfile
import time
from pathlib import Path

here = Path(__file__).resolve().parent
args = argparse.ArgumentParser(description=__doc__)
args.add_argument('--repo', type=Path, default=here.parents[1], help='checkout root')
scenario = args.add_mutually_exclusive_group()
scenario.add_argument('--loss', action='store_true', help='also rejoin a death prompt with personal souls')
scenario.add_argument('--victory', action='store_true', help='also rejoin the first boss victory as a ghost')
scenario.add_argument('--patrols', action='store_true', help='trigger two independent patrols and one shared defeat')
scenario.add_argument('--hands', action='store_true', help='check a sword, a saw and a flask from both sides')
scenario.add_argument('--poison', action='store_true', help='guest casts poison on two targets, verify both views')
scenario.add_argument('--lift', action='store_true', help='guest boards the platform on map 23 with the host')
scenario.add_argument('--park', action='store_true', help='walk the guest across map 6 with local mist disabled')
scenario.add_argument('--heal', action='store_true', help='cast Soul Light from the guest hotbar')
scenario.add_argument('--escape', action='store_true', help='guest takes both players through a door during combat')
scenario.add_argument('--escape-both', action='store_true', help='guest escapes with two separate patrols active')
scenario.add_argument('--flyover', action='store_true', help='look away from Jub-Jub on the guest only')
options = args.parse_args()
options.escape = options.escape or options.escape_both
repo = options.repo.resolve()
mod = repo / 'mod'
template = mod / 'run/gametestserver/gametestworld'
artifacts = Path('build/moddev/artifacts')
assets = Path('build/moddev/minecraft_assets.properties')
first_map = ('Map153' if options.poison or options.hands else 'Map023' if options.lift else
             'Map006' if options.park else 'Map051')
for path in (template / 'level.dat', mod / assets, repo / f'out/maps/{first_map}.vox',
             repo / f'gamedata/Data/{first_map}.rvdata2'):
    if not path.is_file():
        raise SystemExit(f'Missing {path}')
if options.escape and not (repo / 'out/maps/Map054.vox').is_file():
    raise SystemExit('The escape scenario needs map 54')
if not (options.hands or options.poison or options.lift or options.patrols or options.escape or options.heal or options.park) and not (repo / 'out/maps/Map052.vox').is_file():
    raise SystemExit('The rejoin scenario needs map 52')
if (options.loss or options.patrols) and not (repo / 'out/maps/Map101.vox').is_file():
    raise SystemExit('Defeat scenarios need the Library map (101)')
if (options.victory or options.flyover) and not (repo / 'out/maps/Map002.vox').is_file():
    raise SystemExit('The exit scenario needs Lutwidge (2)')
if template.is_symlink() or any(f.is_symlink() for f in template.rglob('*')):
    raise SystemExit('The test world template must not include symlinks')
# Use the cached distribution directly: gradlew itself may download before --offline takes effect.
wrapper = (mod / 'gradle/wrapper/gradle-wrapper.properties').read_text()
version = re.search(r'gradle-([\d.]+)-bin\.zip', wrapper).group(1)
cache = Path(os.environ.get('GRADLE_USER_HOME', Path.home() / '.gradle'))
gradle = next(cache.glob(f'wrapper/dists/gradle-{version}-bin/*/gradle-{version}/bin/gradle'), None)
if not gradle or not (mod / artifacts).is_dir():
    raise SystemExit('Prime the Gradle, NeoForge and Minecraft caches first')
os.umask(0o077)
root = Path(tempfile.mkdtemp(prefix='bs2-pair-')).resolve()
print(f'Test directory: {root}', flush=True)
with socket.socket() as sock:
    sock.bind(('127.0.0.1', 0))
    port = sock.getsockname()[1]


def edit(path, pairs):
    data = path.read_text()
    for key, value in pairs:
        if data.count(key) != 1:
            raise RuntimeError(f'Expected one occurrence of {key} in {path}')
        data = data.replace(key, value)
    path.write_text(data)


def stage(role):
    project = root / role
    project.mkdir()
    host = role == 'Host'
    shutil.copytree(mod / 'gradle', project / 'gradle')
    for name in ['gradle.properties', 'build.gradle', 'settings.gradle']:
        shutil.copy2(mod / name, project / name)
    # NeoForm refreshes the manifest even with Gradle --offline. Reuse the prepared local artifacts.
    shutil.copytree(mod / artifacts, project / artifacts)
    shutil.copyfile(mod / assets, project / assets)
    shutil.copytree((mod if host else root / 'Host') / 'src', project / 'src')
    run = project / 'run'
    run.mkdir()
    if options.park:
        (run / 'config').mkdir()
        (run / 'config/bs2mc-client.toml').write_text(f'parkMist = {str(host).lower()}\n')
    if host:
        shutil.copytree(template, run / 'saves/bs2shot')
        dev = project / 'src/main/java/dev/bs2mc/dev'
        shutil.copyfile(here / 'Pair.java', dev / 'Pair.java')
        edit(dev.parent / 'client/ScreenFx.java', [
            ('private static final FlyoverView flyover', 'public static boolean tracking() { return flyover.active(); }\n    private static final FlyoverView flyover')
        ])
        # Reuse the backup prompt handling and PNG helper only in this temporary copy.
        condition = 'if (mc.level == null || mc.player == null) {'
        edit(dev / 'DevShotClient.java', [
            ('private static void shot(', 'static void shot('),
            ('if (!DevShot.ON) return;', 'if (!DevShot.ON) return;\n        Pair.register();'),
            (condition, 'if (DevShot.ON) { Pair.tick(mc); return; }\n        ' + condition),
        ])
    (run / 'options.txt').write_text('onboardAccessibility:false\npauseOnLostFocus:false\nenableVsync:false\n'
                                     'renderDistance:3\nsimulationDistance:5\nmaxFps:30\nguiScale:2\ntutorialStep:none\n')
    extra = f"""
            programArguments.addAll '--username', 'Bs2{role}', '--width', '854', '--height', '480'
            systemProperty 'pair.dir', project.file('..').canonicalPath
            systemProperty 'pair.flyover', '{str(options.flyover).lower()}'
            systemProperty 'pair.hands', '{str(options.hands).lower()}'
            systemProperty 'pair.poison', '{str(options.poison).lower()}'
            systemProperty 'pair.lift', '{str(options.lift).lower()}'
            systemProperty 'pair.park', '{str(options.park).lower()}'
            systemProperty 'pair.heal', '{str(options.heal).lower()}'
            systemProperty 'pair.host', '{str(host).lower()}'
            systemProperty 'pair.loss', '{str(options.loss).lower()}'
            systemProperty 'pair.victory', '{str(options.victory).lower()}'
            systemProperty 'pair.patrols', '{str(options.patrols).lower()}'
            systemProperty 'pair.escapeBoth', '{str(options.escape_both).lower()}'
            systemProperty 'pair.escape', '{str(options.escape).lower()}'
            systemProperty 'pair.port', '{port}'
            jvmArguments.addAll '-Xmx3G', '-XX:ActiveProcessorCount=2'
    """
    target = "programArguments.addAll '--quickPlaySingleplayer', 'bs2shot'"
    edit(project / 'build.gradle', [
        ("systemProperty 'bs2mc.gameDir', file('../gamedata').absolutePath\n            systemProperty 'bs2mc.mapsDir', file(project.findProperty('bs2MapsDir') ?: '../out/maps').absolutePath",
         "systemProperty 'bs2mc.gameDir', project.property('pairRepo') + '/gamedata'\n            systemProperty 'bs2mc.mapsDir', project.property('pairRepo') + '/out/maps'"),
        (target, (target if host else '') + extra)
    ])


def sockets():
    lines = sp.check_output(['ss', '-ltnH', 'sport', '=', str(port)], text=True)
    return [line.split()[3] for line in lines.splitlines()]


def launch(role):
    folder = root / role
    cmd = ['xvfb-run', '-a', '-s', '-screen 0 1024x640x24 -nolisten tcp', str(gradle),
           '--offline', '--no-daemon', '--max-workers=2', '-x', 'createMinecraftArtifacts',
           '-x', 'downloadAssets', '--console=plain', 'runClientShot', '-PshotMap=-1', f'-PpairRepo={repo}']
    env = dict(os.environ, LC_ALL='C.UTF-8', LIBGL_ALWAYS_SOFTWARE='1', LP_NUM_THREADS='2',
               ALSOFT_DRIVERS='null', TMPDIR=str(folder))
    with open(root / f'{role}.log', 'wb') as log:
        procs[role] = sp.Popen(cmd, cwd=folder, env=env, stdout=log, stderr=sp.STDOUT, start_new_session=True)


def stop(sig, _):
    raise SystemExit(sig)


signal.signal(signal.SIGTERM, stop)
procs = {}
stage('Host')
stage('Guest')
# Reap descendants of xvfb-run in Linux containers without init.
if ctypes.CDLL(None).prctl(36, 1, 0, 0, 0):
    raise RuntimeError('PR_SET_CHILD_SUBREAPER')
try:
    launch('Host')
    deadline = time.monotonic() + 420
    while time.monotonic() < deadline:
        if (root / 'listening').exists() and 'Guest' not in procs:
            bound = sockets()
            print('Listener', bound, flush=True)
            if bound not in ([f'127.0.0.1:{port}'], [f'[::ffff:127.0.0.1]:{port}']):
                raise RuntimeError('Loopback binding not verified')
            (root / 'local').touch()
            launch('Guest')
        if (root / 'abort').exists():
            raise RuntimeError('Aborted')
        for role, proc in procs.items():
            done = root / (role.lower() + 'Done')
            if proc.poll() is not None and (proc.returncode or not done.exists()):
                raise RuntimeError(f'{role} exited {proc.returncode}, check {root / (role + ".log")}')
        if len(procs) == 2 and all(p.poll() == 0 for p in procs.values()):
            break
        time.sleep(1)
    else:
        raise TimeoutError(root)
    if options.flyover:
        required = ['hostTrack', 'guestTrack', 'guestTurn', 'guestFree', 'hostContinues', 'hostFree', 'flightVerified']
        frames = {role: ['track', 'turn', 'free'] for role in ('Host', 'Guest')}
    elif options.hands:
        required = ['hostEquipped', 'guestEquipped', 'hostFlask', 'guestFlask', 'handsVerified']
        frames = {role: ['equipped', 'flask'] for role in ('Host', 'Guest')}
    elif options.poison:
        required = ['hostReady', 'guestReady', 'cast', 'hostPoison', 'guestPoison', 'poisonVerified']
        frames = {role: ['poison'] for role in ('Host', 'Guest')}
    elif options.lift:
        required = ['hostBoard', 'guestBoard', 'guestWalk', 'sharedRide', 'hostLanding', 'guestLanding', 'liftVerified']
        frames = {role: ['ride', 'landing'] for role in ('Host', 'Guest')}
    elif options.park:
        required = ['hostWest', 'guestWest', 'walking', 'eastBank', 'hostAfter', 'guestAfter', 'parkVerified']
        frames = {role: ['west', 'after'] for role in ('Host', 'Guest')}
    elif options.heal:
        required = ['hostWounded', 'guestWounded', 'cast', 'hostHealed', 'guestHealed', 'healVerified']
        frames = {role: ['healed'] for role in ('Host', 'Guest')}
    elif options.escape:
        required = ['troop3', 'hostCombat', 'guestCombat', 'guestExamine', 'guestDoor', 'host54', 'guest54', 'escapeVerified']
        if options.escape_both:
            required.append('twoPatrols')
        frames = {role: ['combat', 'escape'] for role in ('Host', 'Guest')}
    elif options.patrols:
        required = ['firstPatrol', 'hostPatrols', 'guestPatrols', 'patrolWipe', 'hostLibrary', 'guestLibrary', 'patrolVerified']
        frames = {role: ['patrols', 'defeat', 'library'] for role in ('Host', 'Guest')}
    else:
        required = ['both', 'guest51', 'left', 'handoff', 'reward', 'moved', 'guest52', 'host52', 'verified']
        frames = {'Host': ['reader', 'handoff', 'host52'], 'Guest': ['owner', 'guest52']}
    for key in [*required, 'guestDone', 'hostDone']:
        if not (root / key).exists():
            raise RuntimeError(key)
    if options.loss:
        if not (root / 'lossVerified').exists():
            raise RuntimeError('Missing loss verification')
        frames['Host'].append('death')
        frames['Guest'].extend(['readDeath', 'answerDeath', 'library'])
    if options.victory:
        for key in ['ghost52', 'boss184', 'leftVictory', 'ghostRejoined', 'victoryVerified', 'leftAir', 'afterRest', 'revived']:
            if not (root / key).exists():
                raise RuntimeError(f'Missing victory checkpoint: {key}')
        frames['Host'].append('victory')
        frames['Guest'].extend(['ghostVictory', 'ghostRejoined', 'ghost2', 'revived'])
    for role, shots in frames.items():
        for shot in shots:
            png = root / role / 'run/screenshots' / ('bs2mc_' + shot + '.png')
            if not png.read_bytes().startswith(b'\x89PNG\r\n\x1a\n'):
                raise RuntimeError(png)
    if sockets():
        raise RuntimeError('Listener still active')
    print('PASS', root)
finally:
    if any(p.poll() is None for p in procs.values()):
        (root / 'abort').touch()
        for p in procs.values():
            try:
                p.wait(timeout=20)
            except sp.TimeoutExpired:
                os.killpg(p.pid, signal.SIGTERM)
                try:
                    p.wait(timeout=5)
                except sp.TimeoutExpired:
                    os.killpg(p.pid, signal.SIGKILL)
                    p.wait()
    for i in range(20):
        try:
            while os.waitpid(-1, os.WNOHANG)[0]:
                pass
        except ChildProcessError:
            break
        time.sleep(.25)
