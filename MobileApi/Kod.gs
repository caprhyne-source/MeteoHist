// Különálló, csak olvasásra jogosult mobil adatkapcsolat.
// A meglévő időjárási projektet és az aktiválóit nem módosítja.
// A teljes Google-táblázat URL-címe vagy azonosítója is megadható.
const SPREADSHEET_ID = 'IDE_MASOLD_A_TABLAZAT_URL_CIMET';
const START_YEAR = 1980;

function setupMobileApi() {
  const input = SPREADSHEET_ID.trim();
  const match = input.match(/\/spreadsheets\/d\/([A-Za-z0-9_-]+)/);
  const id = match ? match[1] : input;
  if (!/^[A-Za-z0-9_-]{20,}$/.test(id) || id.startsWith('IDE_')) {
    throw new Error('Add meg az időjárási táblázat URL-címét vagy azonosítóját.');
  }
  const rows = cityList_(id);
  if (!rows.length) throw new Error('A Városok munkalap nem tartalmaz adatot.');
  const p = PropertiesService.getScriptProperties();
  p.setProperty('mobileSpreadsheet', id);
  p.deleteProperty('mobileTokenHash');
  Logger.log('Nyilvános, csak olvasási adatkapcsolat beállítva. Városok: ' + rows.length);
}

function json_(x) { return ContentService.createTextOutput(JSON.stringify(x)).setMimeType(ContentService.MimeType.JSON); }
function getValues_(id, range, formatted) {
  return Sheets.Spreadsheets.Values.get(id, range, {valueRenderOption:formatted?'FORMATTED_VALUE':'UNFORMATTED_VALUE'}).values || [];
}
function cityList_(id) {
  const cache = CacheService.getScriptCache(), key = 'cities:' + id;
  const saved = cache.get(key);
  if (saved) return JSON.parse(saved);
  const rows = getValues_(id,"'Városok'!A2:B",true).filter(r=>r[0]&&r[1]).map(r=>({country:r[0],name:r[1]}));
  if (rows.length) cache.put(key,JSON.stringify(rows),300);
  return rows;
}
function yearRows_(id,name,year) {
  if (!cityList_(id).some(c=>c.name===name)) throw new Error('Ismeretlen város');
  const cache = CacheService.getScriptCache();
  const key = 'year:' + id + ':' + name + ':' + year;
  const saved = cache.get(key);
  if (saved) return JSON.parse(saved);
  const title='Időjárás – '+name;
  const meta=Sheets.Spreadsheets.get(id,{fields:'sheets(properties(title))'});
  if (!(meta.sheets||[]).some(s=>s.properties.title===title)) return [];
  const range="'"+title.replace(/'/g,"''")+"'!";
  const dates=getValues_(id,range+'A2:A',true);
  const prefix=String(year)+'-';
  const indexes=[];
  dates.forEach((r,i)=>{if(String(r[0]||'').startsWith(prefix))indexes.push(i+2);});
  if (!indexes.length) return [];
  const rows=getValues_(id,range+'A'+indexes[0]+':N'+indexes[indexes.length-1],true);
  const result = rows.filter(r=>String(r[0]||'').startsWith(prefix)).map(r=>Array.from({length:14},(_,i)=>r[i]??''));
  const payload = JSON.stringify(result);
  if (result.length && payload.length < 45000) cache.put(key,payload,300);
  return result;
}
// A nyilvános végpont kizárólag két, olvasási műveletet enged.
function handleRequest_(q) {
  try {
    const id = PropertiesService.getScriptProperties().getProperty('mobileSpreadsheet');
    if (!id) return json_({ok:false,error:'Az adatkapcsolat még nincs beállítva.'});
    if (!q || typeof q !== 'object') return json_({ok:false,error:'Érvénytelen kérés.'});
    if (q.method === 'getCities') return json_({ok:true,data:cityList_(id)});
    if (q.method === 'getYear' && typeof q.name === 'string' && q.name.length <= 100 &&
        Number.isInteger(q.year) && q.year >= START_YEAR && q.year <= new Date().getFullYear()) {
      return json_({ok:true,data:yearRows_(id,q.name,q.year)});
    }
    return json_({ok:false,error:'Ismeretlen kérés.'});
  } catch (error) {
    console.error('Mobil adatkapcsolat: ' + String(error.message || error));
    return json_({ok:false,error:'Az archívum átmenetileg nem olvasható.'});
  }
}
function doGet(e) {
  const p = (e && e.parameter) || {};
  if (!p.method) return json_({ok:true,service:'MeteoHist',access:'public-read-only'});
  return handleRequest_({method:p.method,name:p.name,year:Number(p.year)});
}
function doPost(e) {
  const body = e && e.postData && e.postData.contents;
  if (!body || body.length > 4096) return json_({ok:false,error:'Érvénytelen kérés.'});
  let q;
  try { q = JSON.parse(body); } catch (_) { return json_({ok:false,error:'Érvénytelen kérés.'}); }
  return handleRequest_(q);
}
