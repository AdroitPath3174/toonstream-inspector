const { chromium } = require("playwright");
const fs = require("fs");

const TARGET =
  "https://ravok.buzz/video/0a09c8844ba8f0936c20bd791130d6b6";

async function main() {
  const browser = await chromium.launch({ headless: true });
  const page = await browser.newPage();

  await page.goto(TARGET, {
    waitUntil: "domcontentloaded",
    timeout: 60000
  });

  await page.waitForTimeout(10000);

  const scripts = await page.locator("script").evaluateAll(nodes =>
    nodes.map(s => ({
      src: s.src,
      type: s.type,
      inline: s.src ? "" : s.textContent
    }))
  );

  fs.writeFileSync(
    "page-script-list.json",
    JSON.stringify(scripts, null, 2)
  );

  console.log(JSON.stringify(scripts, null, 2));

  await browser.close();
}

main().catch(console.error);
