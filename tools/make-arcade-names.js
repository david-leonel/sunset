// Builds app/src/main/assets/arcade-names.tsv, the full names of arcade games by their MAME
// short names ("sf2" -> "Street Fighter II: The World Warrior (World 910522)"), which Sunset uses
// as the titles of arcade and Neo Geo games.
//
// The names come from ES-DE's resources/MAME/mamenames.xml (MIT license, the copy in
// app/src/main/assets/licenses/ES-DE-MIT.txt), which ES-DE generates from MAME's driver list.
//
//   node tools/make-arcade-names.js path/to/mamenames.xml
//
// Each line of the output is "<short name>\t<full name>". Short names that are already their full
// name are left out.
const fs = require('fs');
const path = require('path');

const source = process.argv[2];
if (!source) {
  console.error('usage: node tools/make-arcade-names.js path/to/mamenames.xml');
  process.exit(1);
}
const xml = fs.readFileSync(source, 'utf8');
const unescape = s => s
  .replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&quot;/g, '"').replace(/&apos;/g, "'")
  .replace(/&amp;/g, '&');

const lines = [];
const game = /<game>\s*<mamename>([^<]*)<\/mamename>\s*<realname>([^<]*)<\/realname>\s*<\/game>/g;
let match;
while ((match = game.exec(xml))) {
  const short = unescape(match[1]).trim().toLowerCase();
  const full = unescape(match[2]).replace(/[\t\r\n]+/g, ' ').trim();
  if (short && full && full.toLowerCase() !== short) lines.push(short + '\t' + full);
}
const out = path.join(__dirname, '..', 'app', 'src', 'main', 'assets', 'arcade-names.tsv');
fs.writeFileSync(out, lines.join('\n') + '\n');
console.log(`${lines.length} names, ${fs.statSync(out).size} bytes -> ${out}`);
