import { mkdir, readFile, readdir, rm, writeFile } from 'node:fs/promises'
import { randomUUID } from 'node:crypto'
import { fileURLToPath } from 'node:url'
import { notFound } from '../lib/errors.js'

const saveDir = fileURLToPath(new URL('../.data/saves/', import.meta.url))

function assertSafeId(id) {
  if (!/^[a-zA-Z0-9_-]+$/.test(String(id || ''))) throw notFound()
}

function savePath(id) {
  assertSafeId(id)
  return new URL(`../.data/saves/${id}.json`, import.meta.url)
}

async function ensureSaveDir() {
  await mkdir(saveDir, { recursive: true })
}

export async function listGameRecords() {
  await ensureSaveDir()
  const files = await readdir(saveDir)
  const records = []
  for (const file of files.filter((item) => item.endsWith('.json'))) {
    const raw = await readFile(new URL(`../.data/saves/${file}`, import.meta.url), 'utf8')
    const record = JSON.parse(raw)
    records.push(toGameMeta(record))
  }
  return records.sort((a, b) => new Date(b.updatedAt) - new Date(a.updatedAt))
}

export async function createGameRecord({ name, playerNationId, difficultyId, state }) {
  await ensureSaveDir()
  const now = new Date().toISOString()
  const record = {
    id: randomUUID(),
    name: name || '未命名存档',
    playerNationId,
    difficultyId,
    createdAt: now,
    updatedAt: now,
    state,
  }
  await writeGameRecord(record)
  return record
}

export async function readGameRecord(id) {
  try {
    const raw = await readFile(savePath(id), 'utf8')
    return JSON.parse(raw)
  } catch (error) {
    if (error.code === 'ENOENT') throw notFound('没有找到这个游戏存档。')
    throw error
  }
}

export async function writeGameRecord(record) {
  await ensureSaveDir()
  const next = {
    ...record,
    updatedAt: new Date().toISOString(),
  }
  await writeFile(savePath(next.id), JSON.stringify(next, null, 2), 'utf8')
  return next
}

export async function deleteGameRecord(id) {
  try {
    await rm(savePath(id))
  } catch (error) {
    if (error.code === 'ENOENT') throw notFound('没有找到这个游戏存档。')
    throw error
  }
}

export function toGameMeta(record) {
  return {
    id: record.id,
    name: record.name,
    playerNationId: record.playerNationId,
    difficultyId: record.difficultyId,
    day: record.state?.day ?? 1,
    gameOver: record.state?.gameOver || null,
    createdAt: record.createdAt,
    updatedAt: record.updatedAt,
  }
}
