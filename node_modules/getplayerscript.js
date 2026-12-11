
const { chromium } = require("playwright");
const fs = require("fs");

async function main() {
  const browser = await chromium.launch({ headless: true });
  const page = await browser.newPage();

  await page.goto(
    "https://ravok.buzz/video/0a09c8844ba8f0936c20bd791130d6b6",
    { waitUntil: "domcontentloaded", timeout: 60000 }
  );

  const result = await page.evaluate(async () => {
    const response = await fetch(
      "https://ravok.buzz/player/assets/scripts.php?v=7"
    );

    return {
      status: response.status,
      text: await response.text()
    };
  });

  fs.writeFileSync("main-player-script.js", result.text);

  console.log("HTTP status:", result.status);
  console.log("Script length:", result.text.length);
  console.log("Saved as main-player-script.js");

  await browser.close();
}

main().catch(console.error);
