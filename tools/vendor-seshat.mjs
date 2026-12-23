// Usage: node tools/vendor-seshat.mjs /path/to/falvaro-seshat-checkout
// Recreates the Android adaptation from the upstream source distribution.
import fs from 'node:fs';
import path from 'node:path';
const upstream = process.argv[2];
if (!upstream) throw new Error('Pass the upstream Seshat directory');
const dest = 'app/src/main/cpp/seshat';
fs.mkdirSync(dest, {recursive:true});
for (const name of fs.readdirSync(upstream)) {
  if (/\.(cc|h)$/.test(name) && name !== 'seshat.cc')
    fs.copyFileSync(path.join(upstream,name), path.join(dest,name));
}
fs.cpSync(path.join(upstream,'rnnlib4seshat'), path.join(dest,'rnnlib4seshat'), {recursive:true});
fs.mkdirSync('third_party/seshat', {recursive:true});
fs.copyFileSync(path.join(upstream,'LICENSE'), 'third_party/seshat/LICENSE');
fs.cpSync(path.join(upstream,'Config'), 'app/src/main/assets/seshat/Config', {recursive:true});
const read = f => fs.readFileSync(path.join(dest,f),'utf8').replace(/\r\n/g,'\n');
const write = (f,s) => fs.writeFileSync(path.join(dest,f),s);
let sample = read('sample.cc').replace(/^#include <xercesc\/.*$/gm,'');
const a = sample.indexOf('void Sample::loadInkML(');
const b = sample.indexOf('Sample::~Sample()',a);
if (a < 0 || b < 0) throw new Error('Unexpected upstream sample.cc');
sample = sample.slice(0,a) + 'void Sample::loadInkML(char *) { throw std::runtime_error("Only SCG_INK is supported"); }\n\n' + sample.slice(b);
write('sample.cc',sample);
let header = read('meparser.h').replace('void parse_me(Sample *M);','std::string parse_me(Sample *M);');
write('meparser.h',header);
let parser = read('meparser.cc').replace('void meParser::parse_me(Sample *M)', 'std::string meParser::parse_me(Sample *M)');
const start = parser.indexOf('  //Get Most Likely Hypothesis');
const end = parser.indexOf('\n}',start);
if (start < 0 || end < 0) throw new Error('Unexpected upstream parser');
parser = parser.slice(0,start) + `  Hypothesis *best = tcyk.getMLH();
  if (!best) return "";
  return latexFor(best);
}\n` + parser.slice(end+2);
parser = parser.replace('#include "meparser.h"', () => `#include "meparser.h"
static std::string latexFor(Hypothesis *h) {
  if (!h) return "";
  if (h->pt) return h->pt->getTeX(h->clase);
  const char *pattern = h->prod ? h->prod->get_outstr() : nullptr;
  if (!pattern) return "";
  std::string result;
  for (size_t i=0; pattern[i]; ++i) {
    if (pattern[i]=='$' && (pattern[i+1]=='1' || pattern[i+1]=='2')) {
      result += latexFor(pattern[++i]=='1' ? h->hi : h->hd);
    } else result += pattern[i];
  }
  return result;
}`);
write('meparser.cc',parser);
// Resolve the Boost/std tuple ambiguity in modern Android libc++.
for (const entry of fs.readdirSync(path.join(dest, 'rnnlib4seshat'))) {
  if (!/\.(hpp|cpp)$/.test(entry)) continue;
  const file = 'rnnlib4seshat/' + entry;
  write(file, read(file).replace(/\bmake_tuple\s*\(/g, 'boost::make_tuple('));
}
for (const file of ['rnnlib4seshat/Helpers.hpp', 'rnnlib4seshat/WeightContainer.hpp']) {
  write(file, read(file).replace(/\btuple\s*</g, 'boost::tuple<'));
}
write('rnnlib4seshat/Helpers.hpp', read('rnnlib4seshat/Helpers.hpp')
  .replace(/\bt\.get</g, 't.template get<')
  .replace(/\bfind\(r, t\)/g, '::find(r, t)')
  .replace(/\bminmax_element\(/g, 'std::minmax_element(')
  .replace(/\bdistance\(boost::begin\(r\)/g, 'std::distance(boost::begin(r)')
  .replace('template<class T> static string str(const T& t) {',
    'template<class T> static string str(const vector<T>& v);\ntemplate<class T> static string str(const T& t) {')
  .replace('//return lexical_cast<string>(t);\n}', '//return lexical_cast<string>(t);\n}\ntemplate<class T> static string str(const vector<T>& v) {\n  string result;\n  for (const auto &item : v) { if (!result.empty()) result += " "; result += str(item); }\n  return result;\n}'));
write('rnnlib4seshat/ClassificationLayer.hpp', read('rnnlib4seshat/ClassificationLayer.hpp')
  .replace('((View<real_t>&)outputErrors[pt])[0]', 'outputErrors[pt][0]'));
write('rnnlib4seshat/WeightContainer.cpp', read('rnnlib4seshat/WeightContainer.cpp')
  .replace(/bool additive = true/g, 'bool additive'));
write('rnnlib4seshat/DataExporter.hpp', read('rnnlib4seshat/DataExporter.hpp')
  .replace('return (in >> param);', 'return static_cast<bool>(in >> param);'));
write('sample.cc', read('sample.cc')
  .replace('  RX = RY = 0;', '  stk_dis = nullptr;\n  RX = RY = 0;')
  .replace('    delete[] stk_dis[i];', '    if (stk_dis) delete[] stk_dis[i];')
  .replace('W=(int)(H*R);', 'W=(int)std::min(4096.0f, H*R);'));
write('meparser.cc', read('meparser.cc')
  .replace('new LogSpace*[N]', 'new LogSpace*[N+1]()')
  .replace('for(int i=1; i<N; i++)\n    delete logspace[i];', 'for(int i=1; i<=N; i++)\n    delete logspace[i];')
  .replace('  delete segmentation;', '  delete segmentation;\n  delete gmm_spr;')
  .replace('    }//end for size', '    }//end for size\n    delete c1;'));
write('tablecyk.cc', read('tablecyk.cc')
  .replace('TableCYK::~TableCYK() {', 'TableCYK::~TableCYK() {\n  delete Target;'));
// Upstream is a CLI and uses exit on errors. Convert these to exceptions at the JNI boundary.
function replaceExits(dir) {
  for (const entry of fs.readdirSync(dir,{withFileTypes:true})) {
    const file = path.join(dir,entry.name);
    if (entry.isDirectory()) replaceExits(file);
    else if (/\.(cc|cpp|h|hpp)$/.test(file)) {
      const text = fs.readFileSync(file,'utf8');
      fs.writeFileSync(file,text.replace(/\bexit\s*\([^;\n]*\)\s*;/g,
        'throw std::runtime_error("Seshat failed");'));
    }
  }
}
replaceExits(dest);
