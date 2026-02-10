import { initializeDatabase, closeDatabase } from './postgres.js'

try {
  await initializeDatabase()
  console.log('PostgreSQL 数据表已初始化。')
} catch (error) {
  console.error('PostgreSQL 初始化失败：')
  console.error(error.message)
  process.exitCode = 1
} finally {
  await closeDatabase()
}

