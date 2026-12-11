const { chromium } = require("playwright");
const fs = require("fs");

const TARGET =
  "https://ravok.buzz/video/0a09c8844ba8f0936c20bd791130d6b6";

async function main() {
  const browser = await chromium.launch({ headless: true });
  const page = await browser.newPage();

  const requests = [];

  page.on("request", request => {
    requests.push({
      type: "request",
      url: request.url(),
      resource: request.resourceType()
    });
  });

  page.on("response", response => {
    requests.push({
      type: "response",
      url: response.url(),
      status: response.status()
    });
  });

  console.log("Opening episode page...");

  try {
    const response = await page.goto(TARGET, {
      waitUntil: "domcontentloaded",
      timeout: 60000
    });

    console.log("Page status:", response?.status());
    console.log("Final URL:", page.url());
    console.log("Title:", await page.title());

    await page.waitForTimeout(10000);

    const pageInfo = await page.evaluate(() => ({
      iframes: [...document.querySelectorAll("iframe")].map(f => ({
        src: f.src,
        title: f.title,
        id: f.id
      })),

      videos: [...document.querySelectorAll("video")].map(v => ({
        src: v.src,
        sources: [...v.querySelectorAll("source")].map(s => s.src)
      })),

      links: [...document.querySelectorAll("a")].map(a => a.href)
        .filter(h => /embed|player|stream/i.test(h)),

      scripts: [...document.scripts].map(s => s.src).filter(Boolean)
    }));

    fs.writeFileSync(
      "pageinfo.json",
      JSON.stringify(pageInfo, null, 2)
    );

    fs.writeFileSync(
      "network.json",
      JSON.stringify(requests, null, 2)
    );

    console.log("\nIFRAMES:");
    console.log(JSON.stringify(pageInfo.iframes, null, 2));

    console.log("\nVIDEO ELEMENTS:");
    console.log(JSON.stringify(pageInfo.videos, null, 2));

    console.log("\nPOSSIBLE EMBED LINKS:");
    console.log(JSON.stringify(pageInfo.links, null, 2));

    console.log("\nPLAYER-RELATED SCRIPTS:");
    console.log(pageInfo.scripts.filter(s =>
      /player|embed|video|stream/i.test(s)
    ));

    console.log("\nSaved pageinfo.json and network.json");

  } catch (e) {
    console.log("Inspection error:", e.message);
  }

  await browser.close();
}

main().catch(console.error);
