import { fileURLToPath } from 'node:url';

export async function prepareStage(page) {
    // Resolve HTML, scripts and fonts from the checkout without running a web server.
    const root = new URL('../../', import.meta.url);
    await page.route('https://tertap.test/**', route => {
        const { pathname } = new URL(route.request().url());
        const file = new URL('.' + pathname, root);
        return route.fulfill({ path: fileURLToPath(file) });
    });
    await page.goto('https://tertap.test/scripts/promo/stage.html');
    await page.evaluate(() => window.prepare());
}
