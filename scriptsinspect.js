const { chromium } = require("playwright");
const fs = require("fs");

const TARGET =
  "https://ravok.buzz/video/0a09c8844ba8f0936c20bd791130d6b6";

async function main() {
  const browser = await chromium.launch({ headless: true });
  const page = await browser.newPage();

  const scripts = [];

  page.on("response", async response => {
    const url = response.url();

    if (
      url.includes(".js") ||
      url.includes("scripts.php")
    ) {
      try {
        const body = await response.text();

        scripts.push({
          url,
          body
        });

        console.log("Captured:", url);
      } catch (e) {
        console.log("Could not read:", url);
      }
    }
  });

  await page.goto(TARGET, {
    waitUntil: "domcontentloaded",
    timeout: 60000
  });

  await page.waitForTimeout(15000);

  fs.mkdirSync("player-scripts", { recursive: true });

  for (let i = 0; i < scripts.length; i++) {
    fs.writeFileSync(
      `player-scripts/script-${i}.js`,
      scripts[i].body
    );
  }

  fs.writeFileSync(
    "script-index.json",
    JSON.stringify(
      scripts.map(s => ({
        url: s.url,
        filename: `script-${scripts.indexOf(s)}.js`
      })),
      null,
      2
    )
  );

  console.log("\nCaptured", scripts.length, "scripts.");

  await browser.close();
}

main().catch(console.error);
