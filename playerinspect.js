const { chromium } = require("playwright");
const fs = require("fs");

const TARGET =
  "https://ravok.buzz/video/0a09c8844ba8f0936c20bd791130d6b6";

async function main() {
  const browser = await chromium.launch({ headless: true });
  const page = await browser.newPage();

  const requests = [];

  page.on("request", req => {
    requests.push({
      type: "request",
      url: req.url(),
      resource: req.resourceType()
    });
  });

  page.on("response", res => {
    requests.push({
      type: "response",
      url: res.url(),
      status: res.status(),
      contentType: res.headers()["content-type"] || ""
    });
  });

  await page.goto(TARGET, {
    waitUntil: "domcontentloaded",
    timeout: 60000
  });

  await page.waitForTimeout(15000);

  const playerInfo = await page.evaluate(() => {
    const results = {};

    results.jwplayerExists = typeof window.jwplayer;

    try {
      const player = window.jwplayer();

      results.playerExists = !!player;
      results.state = player.getState();
      results.config = player.getConfig();
      results.playlist = player.getPlaylist();
      results.playlistIndex = player.getPlaylistIndex();

    } catch (e) {
      results.error = e.message;
    }

    results.video = [...document.querySelectorAll("video")].map(v => ({
      src: v.src,
      currentSrc: v.currentSrc,
      type: v.getAttribute("type"),
      readyState: v.readyState,
      networkState: v.networkState
    }));

    return results;
  });

  fs.writeFileSync(
    "playerinfo.json",
    JSON.stringify(playerInfo, null, 2)
  );

  fs.writeFileSync(
    "playernetwork.json",
    JSON.stringify(requests, null, 2)
  );

  console.log("PLAYER CONFIG:");
  console.log(JSON.stringify(playerInfo, null, 2));

  console.log("\nMEDIA-RELATED REQUESTS:");

  console.log(
    requests.filter(r =>
      /m3u8|mpd|mp4|playlist|manifest|stream|source/i.test(r.url)
    )
  );

  console.log("\nSaved playerinfo.json and playernetwork.json");

  await browser.close();
}

main().catch(console.error);
