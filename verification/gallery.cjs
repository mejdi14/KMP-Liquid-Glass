// Run from the build root after both production distributions. Playwright drives a real canvas.
const { chromium } = require('playwright')
const assert = require('node:assert/strict')
const http = require('node:http')
const fs = require('node:fs')
const path = require('node:path')
const root = path.resolve('webApp/build/dist')
const types = { '.html': 'text/html', '.css': 'text/css', '.js': 'application/javascript',
  '.mjs': 'application/javascript', '.wasm': 'application/wasm' }
const server = http.createServer((req, res) => {
  const url = new URL(req.url, 'http://localhost')
  if (url.pathname === '/favicon.ico') return res.writeHead(204).end()
  const file = path.resolve(root, '.' + url.pathname)
  if (!file.startsWith(root + path.sep) || !fs.statSync(file, { throwIfNoEntry: false })?.isFile()) {
    return res.writeHead(404).end()
  }
  res.setHeader('content-type', types[path.extname(file)] || 'application/octet-stream')
  fs.createReadStream(file).pipe(res)
})

async function audit(browser, target, dpr) {
  const context = await browser.newContext({
    viewport: { width: 960, height: 1000 }, deviceScaleFactor: dpr, hasTouch: true,
  })
  const page = await context.newPage()
  const errors = []
  page.on('pageerror', e => errors.push(e.message))
  page.on('console', m => {
    if (m.type() === 'error' || /INVALID_OPERATION|LiquidGlass .*failed/.test(m.text())) errors.push(m.text())
  })
  await page.addInitScript(() => {
    window.canvas = () => document.querySelector('compose-component')?.firstElementChild?.shadowRoot?.querySelector('canvas')
    window.calls = { clear: 0, compileShader: 0 }
    for (const name of Object.keys(calls)) {
      const proto = WebGL2RenderingContext.prototype
      const original = proto[name]
      proto[name] = function (...args) {
        calls[name]++
        if (name === 'clear' && window.stamps) {
          // Several clears can belong to one animation frame.
          const now = document.timeline.currentTime
          if (now !== null && now !== stamps.at(-1)) stamps.push(now)
        }
        return original.apply(this, args)
      }
    }
  })
  const dir = 'build/reports/glass/' + target
  fs.mkdirSync(dir, { recursive: true })
  page.setDefaultTimeout(4500)
  const wait = ms => page.waitForTimeout(ms)
  const read = () => page.locator('body').ariaSnapshot()
  async function check(pattern, interval = 100) {
    for (let i = 0; i < 30; i++) {
      if (pattern.test(await read())) return
      await wait(interval)
    }
    assert.match(await read(), pattern)
  }
  let forced = false
  const backend = () => check(forced ? /Compose fallback · forced/ : /Skia SkSL/)
  const shot = name => page.screenshot({ path: dir + '/' + (forced ? 'fallback-' : '') + name + '.png', scale: 'css' })
  const role = (type, name) => page.getByRole(type, { name, exact: true })
  async function point(node) {
    const box = await node.boundingBox()
    assert.ok(box, 'Missing bounds for ' + node)
    return [box.x + box.width / 2, box.y + box.height / 2]
  }
  async function click(node, settle = 220) {
    await page.mouse.click(...await point(node), { delay: 65 })
    await wait(settle)
  }
  const button = (name, settle) => click(role('button', name), settle)
  const toggle = name => click(role('switch', name))
  const key = name => page.keyboard.press(name)
  async function idle() {
    await wait(900)
    const start = await page.evaluate(() => calls)
    await wait(800)
    assert.deepEqual(await page.evaluate(() => calls), start)
    console.log(target, 'idle', start)
  }
  async function pan(label, mode) {
    await page.evaluate(() => { window.stamps = [] })
    await button(label, 1600)
    const times = await page.evaluate(() => {
      const sample = window.stamps
      window.stamps = null
      return sample
    })
    const gaps = times.slice(1).map((t, i) => t - times[i]).sort((a, b) => a - b)
    assert.ok(gaps.length > 1, 'Expected drawing across frames during pan')
    const quantile = p => gaps[Math.ceil(p * gaps.length) - 1].toFixed(2)
    console.log(target, mode, 'pan intervals', gaps.length, 'median ms', quantile(0.5), 'p95 ms', quantile(0.95))
  }
  async function recover(pattern) {
    await page.evaluate(() => {
      window.old = canvas()
      window.loss = old.getContext('webgl2').getExtension('WEBGL_lose_context')
      loss.loseContext()
    })
    await check(/Graphics paused/)
    await page.evaluate(() => loss.restoreContext())
    await check(pattern)
    await page.waitForFunction(() => canvas() && old !== canvas())
    await wait(300)
    await check(pattern)
    console.log(target, 'fresh canvas', pattern)
  }
  async function choose(name) {
    await button('Examples')
    await click(role('radio', name))
    await check(/button "Examples"/)
  }
  async function held(type, name, number) {
    const [x, y] = await point(role(type, name))
    await page.mouse.move(x, y)
    await page.mouse.down()
    await backend()
    await shot(number + '-held')
    await page.mouse.up()
    await check(new RegExp(name + '" \\[selected\\]'))
  }
  const cases = [
    ['Glass card', async () => {
      await button('Next hour')
      await click(role('radio', 'Frosted'))
      await check(/Frosted" \[checked\]/)
    }],
    ['Glass button', async () => {
      await button('Next stop')
      await check(/Stop 2 of 3/)
    }],
    ['Glass badge', async () => {
      await click(role('radio', 'Ocean'))
      await click(role('radio', 'Fast'))
      await check(/Fast" \[checked\]/)
    }],
    ['Glass checkbox', async () => {
      await click(role('checkbox', 'Morning forecast'))
      await check(/Morning forecast" \[checked\]/)
    }],
    ['Glass switch', async () => {
      await click(role('switch', 'Walking trails'), 55)
      await check(/Walking trails" \[checked\]/)
    }],
    ['Glass tabs', () => held('tab', 'Water', 6)],
    ['Tab bar', () => held('tab', 'Sun', 7)],
    ['Action button', async () => {
      await button('Send invite')
      await check(/Deliver/)
      await shot('8-pending')
      await button('Fail')
      await check(/Retry/)
    }],
    ['Glass slider', async () => {
      const box = await role('slider', 'Text size').boundingBox()
      const y = box.y + box.height - 24
      await page.mouse.move(box.x + box.width * 0.3, y)
      await page.mouse.down()
      await page.mouse.move(box.x + box.width / 2, y, { steps: 6 })
      await backend()
      await shot('9-held')
      await page.mouse.up()
    }],
    ['Slide to confirm', async () => {
      const box = await role('button', 'Slide to upgrade').boundingBox()
      const y = box.y + box.height / 2
      await page.mouse.move(box.x + 28, y)
      await page.mouse.down()
      await page.mouse.move(box.x + box.width * 0.86, y, { steps: 10 })
      await page.mouse.up()
      await check(/Approve/)
      await button('Approve')
      await check(/Room upgraded/)
    }],
    ['Button group', async () => {
      await button('Add guest')
      await check(/3 guests/)
    }],
    ['Input', async () => {
      await button('Clear duration')
      await button('Check duration')
      const error = /Enter 1 to 180 minutes\./
      await check(error)
      const invalid = await read()
      assert.match(invalid, /textbox "Duration in minutes"/)
      assert.equal(invalid.split(error).length - 1, 1, 'Expected one accessible duration error')
      await shot('12-invalid')
      await page.keyboard.type('30', { delay: 90 })
      await button('Check duration')
      await check(/Duration confirmed/)
      assert.doesNotMatch(await read(), error)
    }],
    ['Popover', async () => {
      await button('Rename', 520)
      await check(/Save/)
      await shot('13-open')
      await key('Escape')
    }],
    ['Select', async () => {
      await click(page.getByRole('menu').first(), 510)
      await check(/Gull Point/)
      await shot('14-open')
      await key('Escape')
    }],
    ['Dropdown menu', async () => {
      await button('More', 510)
      await check(/Reverse route/)
      await shot('15-open')
      await key('Escape')
    }],
    ['Menu', async () => {
      await button('Sailing', 510)
      await check(/Seating/)
      await shot('16-open')
      await key('Escape')
    }],
    ['Search', async () => {
      await click(role('textbox', 'Explore'))
      await page.keyboard.type('bay', { delay: 90 })
      await check(/East beach/)
      await shot('17-results')
      await key('ArrowDown')
      await key('Enter')
      await check(/Selected Coral Bay · Trips/)
    }],
    ['Dialog', async () => {
      await button('Time', 520)
      await shot('18-open')
      await button('Switch')
      await check(/19:00/)
    }],
    ['Accordion', async () => {
      await click(role('heading', 'Packing list'))
      await check(/Binoculars/)
    }],
    ['Toast', async () => {
      await button('Check ferry')
      await check(/Checking ferry/)
      await button('See result')
      await check(/On time at 18:30/)
    }],
    ['Date reel', async () => {
      const [x, y] = await point(role('slider', 'Month'))
      await page.mouse.move(x, y)
      await page.mouse.down()
      await page.mouse.move(x, y - 30, { steps: 5 })
      await wait(200)
      await page.mouse.up()
      await check(/Feb 29, 2028/)
    }],
    ['Glass sweep', async () => {
      await button('Simulate failure')
      await check(/load the next scene/)
      if (forced) {
        await button('Custom sweep')
        await check(/Scene changes · 1/)
        return
      }
      // Catch the disabled state during the 180 ms gather, before the scene changes.
      await button('Custom sweep', 0)
      await check(/Custom sweep" \[disabled\]/, 16)
      await recover(/Scene changes · 0/)
      await button('Custom sweep', 350)
      await check(/Scene changes · 1/)
      await shot('22-reveal')
      await recover(/Scene changes · 1/)
      await button('Quick sweep', 1200)
      await check(/Scene changes · 2/)
    }],
  ]
  try {
    await page.goto('http://127.0.0.1:' + server.address().port + '/' + target + '/productionExecutable/index.html')
    await check(/Skia SkSL/)
    await idle()
    await shot('surface')
    // At 960 CSS px this crop contains just the clear lens over stationary waves.
    const preview = () => page.screenshot({ clip: { x: 30, y: 210, width: 230, height: 190 }, scale: 'css' })
    const resting = await preview()
    await page.mouse.move(72, 300)
    await wait(600)
    const hovered = await preview()
    assert.ok(!hovered.equals(resting), 'Hover should change the clear lens')
    await page.mouse.down()
    await wait(600)
    assert.ok(!(await preview()).equals(hovered), 'Press should deepen the effect')
    await page.mouse.up()
    await page.mouse.move(10, 10)
    await idle()
    assert.ok((await preview()).equals(resting), 'The lens should return to rest after exit')
    await button('Pan waves', 500)
    await shot('surface-mid')
    await idle()
    await pan('Reset waves', 'normal')
    await toggle('Force fallback')
    await check(/Compose fallback · forced/)
    await pan('Pan waves', 'fallback')
    await toggle('Force fallback')
    await check(/Skia SkSL/)
    await page.touchscreen.tap(...await point(role('switch', 'Show pressure')))
    await check(/Show pressure" \[checked\]/)
    await toggle('Remove backdrop')
    await check(/Compose fallback/)
    await key('Space')
    await check(/Skia SkSL/)
    for (let i = 0; i < 4; i++) {
      await toggle('Force fallback')
      await check(i % 2 ? /Skia SkSL/ : /Compose fallback · forced/)
    }
    await toggle('Reduce transparency')
    await check(/Compose fallback/)
    await shot('opaque')
    await toggle('Reduce transparency')
    await choose('Diagnostics')
    await toggle('Isolate replay')
    await click(role('radio', '2×'))
    await button('Pan grid', 540)
    await shot('grid')
    await toggle('Force fallback')
    await check(/Compose fallback · forced/)
    await shot('forced')
    await key('Space')
    await check(/Skia SkSL/)
    await page.setViewportSize({ width: 800, height: 720 })
    await page.waitForFunction(scale => canvas().width === 800 * scale && canvas().height === 720 * scale, dpr)
    await recover(/Skia SkSL/)
    await check(/Isolate replay" \[checked\]/)
    await shot('restored')
    await page.setViewportSize({ width: 960, height: 1000 })
    await page.waitForFunction(scale => canvas().width === 960 * scale && canvas().height === 1000 * scale, dpr)
    await wait(350)
    for (forced of [false, true]) {
      if (forced) {
        await toggle('Force fallback')
        await check(/Force fallback" \[checked\]/)
      }
      for (const [index, [name, act]] of cases.entries()) {
        console.log(target, forced ? 'fallback' : 'normal', index + 1, name)
        await choose(name)
        await act()
        await wait(500)
        // Hosted switch, tabs, tab bar and slider keep sampling after the gesture settles.
        if (index + 1 !== 22) await backend()
        await shot(String(index + 1))
        console.log(await read())
      }
    }
    assert.deepEqual(errors, [])
    console.log(target, 'passed')
  } catch (e) {
    console.error(errors, await read())
    await shot('failure')
    throw e
  } finally {
    await context.close()
  }
}

server.listen(0, '127.0.0.1', async () => {
  let browser
  try {
    browser = await chromium.launch({ channel: 'chrome', headless: true, args: ['--enable-gpu', '--use-angle=metal'] })
    const info = await (await browser.newBrowserCDPSession()).send('SystemInfo.getInfo')
    console.log(browser.version(), info.gpu.auxAttributes.glRenderer)
    await audit(browser, 'js', 1)
    await audit(browser, 'wasmJs', 2)
  } catch (e) {
    console.error(e)
    process.exitCode = 1
  } finally {
    await browser?.close()
    server.close()
  }
})
