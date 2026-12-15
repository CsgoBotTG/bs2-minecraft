"""Offline smoke checks for docs/design/interface.html. Requires Playwright and Chromium."""
import os
from pathlib import Path
import shutil

from playwright.sync_api import sync_playwright


SOURCE = Path(__file__).resolve().parents[2] / "docs" / "design" / "interface.html"
SIZES = [(640, 480), (854, 480), (1024, 576), (1366, 768), (1920, 1080)]
SCALES = [(55, 75), (90, 105), (100, 100), (110, 110), (115, 115), (120, 140)]


def check_actions(page):
    key = page.keyboard.press
    click = page.click

    def check(expression):
        assert page.evaluate(expression), expression

    def escape(target):
        key("Escape")
        check(f"mode === '{target}'")

    def drag(source, target):
        page.locator(source).drag_to(page.locator(target))

    key("b")
    check("mode === 'fight'")
    page.keyboard.down("Escape")
    page.keyboard.down("Escape")
    page.keyboard.up("Escape")
    check("mode === 'home'")
    click('#sections [data-page="pause"]')
    click('#pause [data-page="fight"]')
    check("mode === 'fight'")
    escape("home")
    click('#sections [data-page="pause"]')
    key("i")
    check("mode === 'pause'")
    escape("home")
    click('#sections [data-page="exit"]')
    escape("home")
    click('#sections [data-page="exit"]')
    click('#exit [data-page="done"]')
    check("mode === 'done'")
    escape("fight")
    escape("home")
    click('#sections [data-page="hero"]')
    page.hover('[data-bag="5"]')
    check("gear[0] === 0 && $('stats').innerText.includes('24')")
    drag('[data-bag="5"]', '[data-gear="0"]')
    check("gear[0] === 5")
    click('[data-gear="0"]', button="right")
    check("gear[0] === null && bag.includes(5)")
    drag('[data-gear="4"]', '[data-gear="6"]')
    check("gear[4] === null && gear[6] === 4")
    check("new Set([...gear, ...bag].filter(i => i !== null)).size === items.length")
    click('[data-gear="0"]')
    escape("hero")
    escape("home")
    click("#magic")
    check("mode === 'bag' && filter === 4")
    page.hover('[data-bag="19"]')
    key("7")
    check("bar[6] === 19")
    click('[data-filter="1"]')
    drag('[data-bag="15"]', '[data-key="8"]')
    check("bar[8] === 15 && bar[1] === null && stock[15] === 2")
    escape("bag")
    escape("home")
    escape("fight")
    key("g")
    key("3")
    for _ in range(4):
        click("#scene", button="right")
    check("stock[12] === 0 && stock[15] === 2")
    key("v")
    click('[data-skill="7"]')
    click('[data-sector="4"]')
    check("sequence[4] === 7")
    key("Control+z")
    check("sequence[4] === 4")
    click("#empty")
    check("sequence.every(x => x === null)")
    click("#reverse")
    drag('[data-skill="6"]', '[data-sector="2"]')
    click('[data-sector="1"]', button="right")
    click("#applyOrder")
    check("ring[2] === 6 && ring[1] === null")
    escape("fight")
    page.keyboard.down("z")
    page.wait_for_function("opened")
    page.evaluate("""() => {
      for(let i=0;i<20;i++)window.dispatchEvent(new WheelEvent('wheel',{deltaY:10000}))
    }""")
    check("pick === 2 && hot === 2")
    escape("fight")
    page.keyboard.up("z")
    check("current === 0 && $('notice').hidden")
    click('nav [data-page="edit"]')
    drag("#vitals", "#enemy")
    check("draft.vitals.x > 150")
    escape("fight")
    check("saved.vitals.x < 30")


def check_layouts(page):
    def fits(selector):
        bad = page.evaluate("""selector => {
          const frame=$('window').getBoundingClientRect()
          return [...document.querySelectorAll(selector)].filter(el=>{
            const v=el.getBoundingClientRect()
            return v.width && (v.left<frame.left-1 || v.top<frame.top-1 ||
              v.right>frame.right+1 || v.bottom>frame.bottom+1 ||
              (el.matches('button:not(.sector)') && el.scrollWidth>el.clientWidth+2))
          }).map(el=>el.id || el.textContent.trim())
        }""", selector)
        assert not bad, (width, height, hud, menu, bad)

    for width, height in SIZES:
        page.set_viewport_size(dict(width=width, height=height))
        for hud, menu in SCALES:
            # Exercise the actual size buttons, including min/max bounds.
            page.evaluate("""values => {
              document.querySelectorAll('.adjust').forEach((el,i)=>{
                const value=()=>parseInt(el.querySelector('output').value)
                const buttons=el.querySelectorAll('button')
                for(let n=0;n<20 && value()!==values[i];n++)
                  buttons[Number(value()<values[i])].click()
                if(value()!==values[i])throw Error('Scale '+values[i])
              })
            }""", [hud, menu])
            page.click('nav [data-page="edit"]')
            fits("#hud>div,#wheel .sector")
            assert page.evaluate("""() => {
              const r=[...hud.children].map(el=>el.getBoundingClientRect())
              return r.every((a,i)=>r.slice(i+1).every(b=>
                Math.min(a.right,b.right)-Math.max(a.left,b.left)<=1 ||
                Math.min(a.bottom,b.bottom)-Math.max(a.top,b.top)<=1))
            }"""), (width, height, hud)
            page.click("#cancel")
            page.keyboard.press("Escape")
            assert page.evaluate("mode === 'home'")
            fits("#paper,#hero,#sections button")
            for panel in ("pause", "exit"):
                page.click(f'#sections [data-page="{panel}"]')
                assert page.is_visible("#" + panel)
                fits("#systemMenu section,#systemMenu button")
                page.keyboard.press("Escape")
            page.click('#sections [data-page="hero"]')
            page.hover('[data-bag="5"]')
            fits("#paper,#gear button,#desc,#belt,#stats,#bag button")
            page.keyboard.press("i")
            fits("#paper,#bag button,#filters button,#desc,#belt")
            page.keyboard.press("v")
            fits("#paper,#preview,#orderList button")
            page.click('nav [data-page="talk"]')
            assert page.is_hidden("#hud") and page.is_hidden("#aim")
            page.click("#rearTest")
            fits("#speech,#rear,#vitals")
            assert page.evaluate("""!$('hud').hidden && !$('hot').offsetWidth &&
              ['rear','vitals'].every(id=>$(id).getBoundingClientRect().bottom <
                $('speech').getBoundingClientRect().top)""")
            page.keyboard.press("Escape")


def main():
    if not __debug__:
        raise SystemExit("Run without -O so assertions are active")
    with sync_playwright() as pw:
        browser = pw.chromium.launch(executable_path=os.getenv("CHROMIUM") or shutil.which("chromium"))
        try:
            errors = []
            for suite in (check_actions, check_layouts):
                page = browser.new_page(offline=True)
                page.on("pageerror", lambda e: errors.append(str(e)))
                page.set_default_timeout(4000)
                page.set_content(SOURCE.read_text(encoding="utf-8"))
                suite(page)
                assert not errors, errors
                page.close()
                print(suite.__name__, "OK")
        finally:
            browser.close()


if __name__ == "__main__":
    main()
