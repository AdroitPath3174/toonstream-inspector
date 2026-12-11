
const { chromium } = require("playwright");

(async () => {
    const browser = await chromium.launch({ headless: true });
    const page = await browser.newPage();

    await page.goto(
        "https://tooniboy.xyz/episode/jujutsu-kaisen-1x1/",
        { waitUntil: "domcontentloaded", timeout: 60000 }
    );

    console.log("\n========== PROVIDER BUTTON HTML ==========\n");

    const buttons = await page.locator(".aa-tbs-video").evaluateAll(
        elements => elements.map(element => element.outerHTML)
    );

    console.log(buttons.join("\n\n"));

    console.log("\n========== PLAYER CONTAINER HTML ==========\n");

    const players = await page.locator("#aa-options").evaluate(
        element => element.outerHTML
    );

    console.log(players.substring(0, 20000));

    await browser.close();
})();
