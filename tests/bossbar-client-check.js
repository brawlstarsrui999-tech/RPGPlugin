const net = require('net')
const SRV_SOCK = process.env.SRV_SOCK || '/tmp/rpg-srv.sock'
const fs = require('fs')
const mineflayer = require('mineflayer')

function consoleCmd (line) {
  return new Promise((resolve) => {
    let done = false
    const finish = () => { if (!done) { done = true; s.destroy(); resolve() } }
    const s = net.createConnection(SRV_SOCK, () => {
      s.write(line + '\n')
    })
    s.setTimeout(2000, finish)
    s.on('data', finish)
    s.on('close', finish)
    s.on('error', finish)
  })
}
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))

async function main () {
  const bot = mineflayer.createBot({
    host: '127.0.0.1',
    port: 25565,
    username: 'BarClient',
    version: '1.21.11',
    auth: 'offline'
  })

  let addCount = 0
  let removeCount = 0
  const addUuids = new Set()
  const removedUuids = new Set()
  let maxBarsSeen = 0

  bot._client.on('boss_bar', (pkt) => {
    if (pkt.action === 0) {
      addCount++
      addUuids.add(pkt.entityUUID)
    } else if (pkt.action === 1) {
      removeCount++
      removedUuids.add(pkt.entityUUID)
    }
    setTimeout(() => {
      if (bot.bossBars.length > maxBarsSeen) maxBarsSeen = bot.bossBars.length
    }, 20)
  })

  await new Promise((resolve, reject) => {
    const to = setTimeout(() => reject(new Error('spawn timeout')), 20000)
    bot.on('spawn', () => {
      clearTimeout(to)
      resolve()
    })
    bot.on('error', reject)
  })
  console.log('BarClient spawned')
  await sleep(1500)

  // Prepare clean dry area & Botanic level 20 via console
  await consoleCmd('difficulty peaceful')
  await consoleCmd('gamerule doMobSpawning false')
  await consoleCmd('forceload add 690 690 715 715')
  await sleep(800)
  await consoleCmd('minecraft:fill 695 109 695 705 109 705 minecraft:stone')
  await consoleCmd('minecraft:fill 695 110 695 705 135 705 minecraft:air')
  await consoleCmd('rpg admin reset BarClient')
  await consoleCmd('rpg admin choose BarClient')
  await consoleCmd('rpg admin level BarClient 20')
  await consoleCmd('tp BarClient 700.5 110 700.5')
  await consoleCmd('rpg admin info BarClient')
  await sleep(1000)

  // Trigger spirit (30s), bloom (15s), forest (20s) via in-game chat commands
  const t0 = Date.now()
  bot.chat('/rpg cast spirit')
  await sleep(400)
  bot.chat('/rpg cast bloom')
  await sleep(400)
  bot.chat('/rpg cast forest')

  // Sample max simultaneous bars on client throughout
  const barLog = []
  let sampling = true
  const sampler = setInterval(() => {
    barLog.push(bot.bossBars.length)
    if (bot.bossBars.length > maxBarsSeen) maxBarsSeen = bot.bossBars.length
  }, 50)

  // Check at ~2s after start: 1 bar showing Forest
  await sleep(1200)
  const atEarlyCount = bot.bossBars.length
  const atEarlyTitle = bot.bossBars.length ? JSON.stringify(bot.bossBars[0].title) : ''
  const atEarlyAddUuids = addUuids.size
  console.log('EARLY (~1.6s): bot.bossBars.length=', atEarlyCount, 'addUuids=', atEarlyAddUuids)

  // Wait until 16s after start (Bloom 15s done, Forest still active until 20s, Spirit until 30s)
  const waitMs = Math.max(0, 16_200 - (Date.now() - t0))
  await sleep(waitMs)
  const afterBloomCount = bot.bossBars.length
  const afterBloomTitle = bot.bossBars.length ? JSON.stringify(bot.bossBars[0].title) : ''
  console.log('AFTER 16.2s (Bloom should be gone, 1 bar left):', afterBloomCount, afterBloomTitle.slice(0, 180))

  // Wait until 21s after start (Forest 20s done too, only Spirit bar left = 1)
  await sleep(Math.max(0, 21_200 - (Date.now() - t0)))
  const afterForestCount = bot.bossBars.length
  const afterForestTitle = bot.bossBars.length ? JSON.stringify(bot.bossBars[0].title) : ''
  console.log('AFTER 21.2s (Forest gone, only Spirit bar left):', afterForestCount, afterForestTitle.slice(0, 180))

  // Wait until 31s after start (Spirit 30s done too -> zero bars!)
  await sleep(Math.max(0, 31_000 - (Date.now() - t0)))
  const afterSpiritCount = bot.bossBars.length
  await sleep(2000)
  const afterSpiritCountStable = bot.bossBars.length

  sampling = false
  clearInterval(sampler)

  const result = {
    atEarlyCount,
    atEarlyAddUuids,
    afterBloomCount,
    afterBloomHasForest: afterBloomTitle.includes('Лес'),
    afterForestCount,
    afterForestHasSpirit: afterForestTitle.includes('Дух Природы'),
    afterSpiritCount,
    afterSpiritCountStable,
    maxSimultaneousBarsSeen: maxBarsSeen,
    maxSampledInArray: barLog.length ? Math.max(...barLog) : 0,
    addCountPackets: addCount,
    removeCountPackets: removeCount,
    distinctBarUuidsAdded: addUuids.size,
    removedUuidsCount: removedUuids.size
  }
  fs.writeFileSync('/tmp/mc-bot/bar-result.json', JSON.stringify(result, null, 2))
  console.log('BARCHECK_RESULT ' + JSON.stringify(result))
  bot.quit()
  setTimeout(() => process.exit(0), 1000)
}

main().catch((e) => {
  console.error('BARPROBE FAILED', e)
  fs.writeFileSync('/tmp/mc-bot/bar-error.txt', String(e && e.stack || e))
  process.exit(1)
})
