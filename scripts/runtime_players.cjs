/* Real-player acceptance on an isolated server prepared by runtime_matrix.py.
 * Dependencies: npm install --prefix /tmp/zenrtp-bots minecraft-protocol
 * NODE_PATH=/tmp/zenrtp-bots/node_modules node scripts/runtime_players.cjs <server-dir> <java> <protocol-version>
 * Deliberately overwrites ONLY the supplied isolated server's test configuration.
 */
const fs = require('fs');
const path = require('path');
const { spawn } = require('child_process');
const crypto = require('crypto');
const assert = require('assert');
const mc = require('minecraft-protocol');
const ChatMessage = require('prismarine-chat')(process.argv[4]);
const [directory, java, version] = process.argv.slice(2);
if (!directory || !java || !version) throw new Error('Expected isolated server directory, Java executable, protocol version');
const plugin = path.join(directory, 'plugins', 'ZenRTP');
fs.mkdirSync(plugin, { recursive: true });
const base = `world-whitelist: []\nworld-blacklist: []\nmin-distance: 32\nmax-distance: 64\nmin-y: -64\nmax-y: 300\nteleport-delay: 1\ncooldown: 0\nmax-attempts: 100\npreload-chunks: true\npreload-radius: 1\navoid-near-players: true\navoid-player-radius: 5\nrequire-sky-visibility: false\nlog-teleports: true\ndebug: true\nhunger-cost: 1\nxp-cost: 1\nrequire-costs: true\n`;
const benchmark = process.env.ZENRTP_BENCHMARK === '1';
const reproduceTitle = process.env.ZENRTP_TITLE_REPRO === '1';
const effectiveConfig = reproduceTitle ? base.replace('teleport-delay: 1', 'teleport-delay: 4') : benchmark ? base.replace('teleport-delay: 1', 'teleport-delay: 0').replace('preload-radius: 1', 'preload-radius: 2').replace('hunger-cost: 1', 'hunger-cost: 0').replace('xp-cost: 1', 'xp-cost: 0').replace('debug: true', 'debug: false').replace('avoid-near-players: true', 'avoid-near-players: false') : base;
fs.writeFileSync(path.join(plugin, 'config.yml'), effectiveConfig);
fs.appendFileSync(path.join(directory, 'server.properties'), '\nallow-flight=true\n');
const server = spawn(java, ['-Xms256M', '-Xmx1536M', '-jar', 'server.jar', '--nogui'], { cwd: directory });
let output = '';
let serverExit = null;
server.on('exit', code => { serverExit = code; });
const log = fs.createWriteStream(path.join(directory, 'players.log'));
for (const stream of [server.stdout, server.stderr]) stream.on('data', chunk => { output += chunk.toString(); log.write(chunk); });
const command = text => server.stdin.write(text + '\n');
const sleep = ms => new Promise(resolve => setTimeout(resolve, ms));
async function until(check, label, timeout = 30000) {
  const end = Date.now() + timeout;
  while (Date.now() < end) { if (check()) return; if (serverExit !== null) throw new Error('Server exited early: ' + serverExit + '\n' + output.slice(-7000)); await sleep(25); }
  throw new Error('Timed out: ' + label + '\n' + output.slice(-5000));
}
const clients = [];
function bot(name) {
  const client = mc.createClient({ host: '127.0.0.1', port: Number(process.argv[5] || 25589), username: name, auth: 'offline', version });
  const state = { client, messages: [], position: null, packets: new Set(), joined: false, level: null, titles: [], titleHistory: [], timing: null };
  client.on('error', error => { state.error = error.message; });
  client.on('packet', (packet, meta) => {
    state.packets.add(meta.name);
    if (meta.name === 'set_title_time') state.timing = packet;
    if (meta.name === 'set_title_text' || meta.name === 'set_title_subtitle') {
      const text = ChatMessage.fromNotch(packet.text).toString();
      const entry = { type: meta.name, text, timing: state.timing, at: Date.now() }; state.titles.push(entry); state.titleHistory.push(entry);
    }
    if (meta.name === 'clear_titles') { const entry = { type: meta.name, at: Date.now() }; state.titles.push(entry); state.titleHistory.push(entry); }
    if (meta.name === 'experience') state.level = packet.level;
    if (meta.name === 'position') {
      state.position = packet;
      client.write('teleport_confirm', { teleportId: packet.teleportId });
      state.joined = true;
    }
  });
  client.on('systemChat', packet => state.messages.push(JSON.stringify(packet)));
  clients.push(state); return state;
}
async function main() {
  await until(() => output.includes('Done ('), 'server startup', 240000);
  const alice = bot('ZenTestAlice'), bob = bot('ZenTestBob');
  await until(() => alice.joined && bob.joined, 'two player logins');
  command('op ZenTestAlice'); command('op ZenTestBob');
  command('effect give ZenTestAlice minecraft:saturation 1 255 true');
  command('experience set ZenTestAlice 10 levels'); command('experience set ZenTestBob 10 levels');
  await sleep(1000);
  if (reproduceTitle) {
    alice.client.chat('/rtp world');
    await until(() => alice.titles.some(title => title.text === 'TELEPORTING...'), 'pending title reproduction');
    const pending = alice.titles.find(title => title.text === 'TELEPORTING...');
    await sleep(3100);
    const evidence = { timing: pending.timing, elapsed_ms: Date.now() - pending.at,
      request_still_pending: !alice.messages.some(text => text.includes('Teleported!')) };
    evidence.expired_while_pending = (pending.timing.fadeIn + pending.timing.stay + pending.timing.fadeOut) * 50 < evidence.elapsed_ms && evidence.request_still_pending;
    fs.writeFileSync(path.join(directory, 'title-reproduction.json'), JSON.stringify(evidence, null, 2) + '\n');
    assert(!evidence.expired_while_pending, 'title expired before the countdown finished');
    console.log('PASS: held title reproduction'); return;
  }
  if (benchmark) {
    const samples = [];
    for (let i = 0; i < 30; i++) {
      const offset = alice.messages.length, start = process.hrtime.bigint();
      alice.client.chat('/rtp world');
      await until(() => alice.messages.slice(offset).some(text => text.includes('Teleported!')), 'benchmark RTP');
      if (i >= 10) samples.push(Number(process.hrtime.bigint() - start) / 1e6);
    }
    samples.sort((a, b) => a - b);
    fs.writeFileSync(path.join(directory, 'benchmark.json'), JSON.stringify({ warmup: 10, samples: 20,
      median_ms: samples[10], p95_ms: samples[18], timings_ms: samples }, null, 2) + '\n');
    console.log('PASS: benchmark', samples[10], samples[18]); return;
  }
  alice.client.chat('/rtp world');
  await until(() => alice.messages.some(text => text.includes('Teleported!')), 'self RTP');
  await until(() => alice.level === 9, 'exactly one XP charge');
  assert([...alice.packets].some(name => name.includes('sound')), 'sound packet');
  assert(alice.titles.some(title => title.type === 'set_title_text' && title.text === 'TELEPORTING...' && title.timing?.stay > 60), 'held pending title and timing');
  assert(alice.titles.some(title => title.type === 'set_title_subtitle' && title.text === 'Finding safe location...'), 'pending subtitle');
  assert(alice.titles.some(title => title.type === 'set_title_text' && title.text === 'TELEPORTED!' && title.timing?.stay === 40), 'success title with configured timing');
  assert(alice.titles.some(title => title.type === 'set_title_subtitle' && title.text === 'Welcome to your new location!'), 'success subtitle');
  assert(alice.packets.has('entity_effect'), 'post teleport potion packet');
  const successes = alice.messages.filter(text => text.includes('Teleported!')).length;
  // Put sender and target in distinct Folia regions, then exercise cross-region /rtpo.
  command('tp ZenTestBob 5000 80 5000'); await sleep(1500);
  bob.client.chat('/rtpo ZenTestAlice');
  await until(() => alice.messages.some(text => text.includes('ZenTestBob') && text.includes('teleported')), 'cross-region RTP other');
  await until(() => alice.level === 8, 'exactly one XP charge for remote RTP');
  assert.equal(alice.messages.filter(text => text.includes('Teleported!')).length, successes);
  // Initiate from console into Nether and End, exercising cross-world transfer.
  const netherStart = output.length; command('rtpo ZenTestAlice world_nether');
  await until(() => output.slice(netherStart).includes('ZenTestAlice teleported to Location{world=CraftWorld{name=world_nether}'), 'Nether RTP', 60000);
  const endStart = output.length; command('rtpo ZenTestAlice world_the_end');
  await until(() => output.slice(endStart).includes('ZenTestAlice teleported to Location{world=CraftWorld{name=world_the_end}'), 'End RTP', 60000);
  // Reload during a pending delayed request, then cancel it by moving on the same world.
  fs.writeFileSync(path.join(plugin, 'config.yml'), base.replace('teleport-delay: 1', 'teleport-delay: 4'));
  const reloadStart = output.length; command('zenrtp reload');
  await until(() => output.slice(reloadStart).includes('Configuration has been reloaded successfully'), 'configuration reload');
  alice.messages.length = 0; alice.titles.length = 0; alice.client.chat('/rtp');
  await until(() => alice.messages.some(text => text.includes('Preparing random teleport')), 'delayed request');
  await until(() => alice.titles.some(title => title.text === 'TELEPORTING...'), 'pending title before cancellation');
  // Keep the pending request alive longer than the old two-second stay time.
  await sleep(3100);
  assert(alice.titles.find(title => title.text === 'TELEPORTING...').timing.stay > 80, 'pending title covers the entire countdown');
  const at = alice.position;
  alice.client.write('position', { x: at.x + 1, y: at.y, z: at.z, onGround: true, flags: { onGround: true, hasHorizontalCollision: false } });
  await until(() => alice.messages.some(text => text.includes('Random teleport cancelled')), 'movement cancellation');
  await until(() => alice.titles.some(title => title.text === 'TELEPORT CANCELLED!' && title.timing?.stay === 40), 'cancelled title replacement');
  assert(alice.titles.some(title => title.type === 'clear_titles'), 'pending title explicitly cleared');
  await sleep(4500);
  assert(!alice.messages.some(text => text.includes('Teleported!')), 'cancelled request must not teleport');
  alice.client.chat('/rtp'); await sleep(500); alice.client.end(); await sleep(4500);
  assert(!output.includes('Server API failed:'), 'no scheduler reflection failures');
  assert(!output.includes('RTP failed for'), 'no request exceptions');
  console.log('PASS: self RTP, titles/effects, remote-region /rtpo, Nether/End, reload, movement cancellation, disconnect');
}
(async () => {
  let failed = false;
  try { await main(); }
  catch (error) { console.error(error); failed = true; }
  finally {
    for (const state of clients) state.client.end();
    if (server.exitCode === null && server.signalCode === null) {
      command('stop');
      const force = setTimeout(() => server.kill('SIGKILL'), 45000);
      await new Promise(resolve => server.on('close', resolve)); clearTimeout(force);
    }
    if (server.exitCode !== 0) failed = true;
    log.end();
    fs.writeFileSync(path.join(directory, 'players-result.json'), JSON.stringify({ status: failed ? 'fail' : 'pass', protocol: version, title_packets: clients[0]?.titleHistory, client_errors: clients.map(client => client.error).filter(Boolean), plugin_sha256: crypto.createHash('sha256').update(fs.readFileSync(path.join(directory, 'plugins', 'ZenRTP.jar'))).digest('hex') }, null, 2) + '\n');
    process.exitCode = failed ? 1 : 0;
  }
})();
