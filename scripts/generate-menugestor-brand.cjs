// Generate all brand assets from the same vector geometry.
// Usage: node scripts/generate-menugestor-brand.cjs [path-to-sharp]
const fs = require('node:fs');
const path = require('node:path');
const sharp = require(process.argv[2] || 'sharp');
const root = path.resolve(__dirname, '..');
const blue = '#173A5E';
const gold = '#F2B544';
const monogram = 'M30 65V33H39L54 50L69 33H78V65H69V47L54 64L39 47V65Z';
const tray = 'M33 73H75';
const shape = `<path fill="#FFFFFF" d="${monogram}"/><path d="${tray}" fill="none" stroke="${gold}" stroke-width="6" stroke-linecap="round"/>`;
const svg = (body, size = 108) => `<svg xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="0 0 108 108">${body}</svg>`;
const tile = svg(`<rect width="108" height="108" rx="25" fill="${blue}"/>${shape}`);
const round = svg(`<circle cx="54" cy="54" r="54" fill="${blue}"/>${shape}`);
const foreground = svg(shape);
const write = (name, data) => {
  const dest = path.join(root, name);
  fs.mkdirSync(path.dirname(dest), {recursive: true});
  fs.writeFileSync(dest, data);
};
async function raster(source, name, size, webp = false) {
  const image = sharp(Buffer.from(source)).resize(size, size);
  write(name, await (webp ? image.webp({lossless: true}) : image.png()).toBuffer());
}
async function main() {
  write('site-menugestor/assets/menugestor-mark.svg', tile);
  await raster(tile, 'site-menugestor/assets/menugestor-icon.png', 512);
  await raster(tile, 'site-menugestor/assets/apple-touch-icon.png', 180);
  await raster(svg(`<rect width="108" height="108" fill="${blue}"/>${shape}`), 'app/src/main/ic_launcher-playstore.png', 512);
  for (const [density, size] of Object.entries({mdpi:48, hdpi:72, xhdpi:96, xxhdpi:144, xxxhdpi:192})) {
    const dir = `app/src/main/res/mipmap-${density}`;
    await raster(tile, `${dir}/ic_launcher.webp`, size, true);
    await raster(round, `${dir}/ic_launcher_round.webp`, size, true);
    await raster(foreground, `${dir}/ic_launcher_foreground.webp`, Math.round(size * 108 / 48), true);
  }
  const androidShape = `<path android:fillColor="#FFFFFF" android:pathData="${monogram}"/>
    <path android:pathData="${tray}" android:fillColor="@android:color/transparent" android:strokeColor="${gold}" android:strokeWidth="6" android:strokeLineCap="round"/>`;
  const vector = body => `<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    ${body}
</vector>
`;
  write('app/src/main/res/drawable/ic_menugestor_foreground.xml', vector(androidShape));
  write('app/src/main/res/drawable/logo_menugestor.xml', vector(`<path android:fillColor="${blue}" android:pathData="M25,0H83Q108,0 108,25V83Q108,108 83,108H25Q0,108 0,83V25Q0,0 25,0Z"/>${androidShape}`));
  const lockup = `<svg xmlns="http://www.w3.org/2000/svg" width="900" height="240" viewBox="0 0 900 240"><rect width="900" height="240" rx="24" fill="#F5F7FA"/><g transform="translate(48 48) scale(1.333333)"><rect width="108" height="108" rx="25" fill="${blue}"/>${shape}</g><text x="224" y="127" font-family="Arial, sans-serif" font-size="64" font-weight="700" fill="${blue}">MenuGestor</text><text x="227" y="167" font-family="Arial, sans-serif" font-size="22" fill="#64748B">Gestão que alimenta sua operação.</text></svg>`;
  write('site-menugestor/assets/menugestor-brand.svg', lockup);
  write('site-menugestor/assets/menugestor-brand.png', await sharp(Buffer.from(lockup)).png().toBuffer());
  console.log('MenuGestor: SVG, Android vectors, launcher icons and brand preview generated.');
}
main().catch(error => { console.error(error); process.exitCode = 1; });
