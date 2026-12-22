// Developer tool. Pass the native resvg-js binding path or install @resvg/resvg-js.
const fs = require('node:fs');
const native = process.argv[2];
const { Resvg } = require(native || '@resvg/resvg-js');
const root = 'app/src/main/assets';
const out = root + '/pinouts';
fs.mkdirSync(out, { recursive: true });
const index = [];
for (const name of fs.readdirSync(root + '/boards').filter(f => f.endsWith('.svg')).sort()) {
  const svg = fs.readFileSync(root + '/boards/' + name);
  const options = { fitTo: {mode: 'width', value: name.startsWith('esp') ? 960 : 1792},
                    font: {defaultFontFamily: 'Arial', sansSerifFamily: 'Arial', loadSystemFonts:true} };
  const doc = new Resvg(svg, native ? JSON.stringify(options) : options);
  const file = name.slice(0,-4).replace(/[^a-z0-9]+/g,'_') + '.png';
  if(index.some(line => line.endsWith('|' + file)))throw Error('Duplicate file');
  fs.writeFileSync(out + '/' + file, doc.render().asPng());
  index.push(name.slice(0,-4).toUpperCase() + '|' + file);
}
fs.writeFileSync(root + '/pinouts.txt', index.join('\n') + '\n');
