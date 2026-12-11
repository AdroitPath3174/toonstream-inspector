
const { chromium } = require("playwright");

(async () => {
    const browser = await chromium.launch({ headless: true });
    const page = await browser.newPage();

    await page.goto(
        "https://tooniboy.xyz/series/jujutsu-kaisen/season/3",
        { waitUntil: "domcontentloaded", timeout: 60000 }
    );

    const episodes = await page.locator("li article.episodes").evaluateAll(cards =>
        cards.map(card => ({
            number: card.querySelector(".num-epi")?.innerText.trim(),
            url: card.querySelector("a.lnk-blk")?.getAttribute("href")
        }))
    );

    console.log("Season 3 episode count:", episodes.length);
    console.log(JSON.stringify(episodes, null, 2));

    await browser.close();
})();
