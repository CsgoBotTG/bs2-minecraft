"""Optional offline integration check. Requires Python Playwright and Chromium."""
import os
import shutil
from pathlib import Path
from playwright.sync_api import sync_playwright, expect

html = Path(__file__).with_name("index.html").resolve()
with sync_playwright() as api:
    browser = api.chromium.launch(executable_path=os.getenv("CHROMIUM") or shutil.which("chromium"))
    context = browser.new_context(offline=True)
    page = context.new_page()
    errors = []
    page.on("pageerror", lambda error: errors.append(str(error)))
    page.on("request", lambda req: errors.append(req.url) if req.url != html.as_uri() else None)
    page.set_content(html.read_text(encoding="utf-8"))
    expect(page.locator("#maps option")).to_have_count(410)
    page.locator("#search").fill("e39")
    expect(page.locator("#events summary")).to_have_count(1)
    expect(page.locator("#ev39 summary")).to_contain_text("(2, 0)")
    page.locator("#ev39 summary").click()
    expect(page.locator("#ev39 pre").first).to_contain_text("V885+=1")
    for query in ("S884", "v881", "2, 0"):
        page.locator("#search").fill(query)
        expect(page.locator("#ev39")).to_have_count(1)
    page.locator("#search").fill("V88")
    expect(page.locator("#ev39")).to_have_count(0)
    page.locator("#clear").click()
    page.locator("[data-mode=story]").click()
    expect(page.locator("#ev39")).to_have_count(1)
    page.locator("#id").fill("97")
    page.locator("#id").press("Tab")
    page.locator("[data-mode=region]").click()
    expect(page.locator("#evR10 summary")).to_contain_text("CE71")
    page.locator("#maps").select_option("52")
    page.locator("[data-mode=door]").click()
    page.locator("#ev18 summary").click()
    page.locator('#ev18 a[href="#2"]').first.click()
    expect(page.locator("#id")).to_have_value("2")
    page.go_back()
    expect(page.locator("#id")).to_have_value("52")

    # Exercise the same map selector handler on every ID. Avoid filling browser history.
    counts = page.evaluate("""() => {
      let total=0, n=0, regions=0;
      history.replaceState(null, '', '#52');
      window.onhashchange = null;
      for (const id of Object.keys(db)) {
        const [name,w,h,events,cells] = db[id];
        const select = document.getElementById('maps');
        select.value=id;
        select.dispatchEvent(new Event('change'));
        if (String(mid)!==id || !document.getElementById('xy').textContent.includes(w+'×'+h)
            || visible.length!==Object.keys(events).length || !grid?.[0]) throw Error('map '+id);
        for (const [key,[x,y,,pages]] of Object.entries(events)) {
          const el = document.getElementById('ev'+key);
          if (!el?.querySelector('summary').textContent.includes('('+x+', '+y+')') ||
              el.querySelectorAll('h3').length!==pages.length) throw Error(id+'/e'+key);
          total++;
          n+=pages.length;
        }
        for (const [r,[ce,,points]] of Object.entries(cells)) {
          if (!document.getElementById('evR'+r)) throw Error(id+'/R'+r);
          regions+=points.length;
        }
        for (const link of document.querySelectorAll('#events a'))
          if (!Object.hasOwn(db,link.hash.slice(1))) throw Error(link.hash);
      }
      return [total,n,regions];
    }""")
    assert counts == [12379, 23578, 792], counts
    assert not errors, errors
    print("Offline Chromium OK: 410 maps,", *counts)
    browser.close()
