import { ElMessage } from 'element-plus'
import http from './http'

export const AI_CODES = new Set(['AI_HUB', 'APP_EQKB', 'APP_SAFETY', 'APP_RDKB', 'APP_APS', 'APP_VOUCHER', 'APP_RECON'])
export const YANWEI_CODES = new Set(['EXT_YANWEI_ARCHIVE', 'EXT_YANWEI_QUALITY', 'EXT_YANWEI_ORDER', 'EXT_YANWEI_REPORT'])
const YANWEI_ENTRY = {
  EXT_YANWEI_ARCHIVE: 'draw',
  EXT_YANWEI_QUALITY: 'qc',
  EXT_YANWEI_ORDER: 'order',
  EXT_YANWEI_REPORT: 'delivery'
}

function openHref(href, replace) {
  if (replace) {
    window.location.replace(href)
    return true
  }
  const tab = window.open('about:blank', '_blank')
  if (!tab) {
    ElMessage.warning('浏览器拦截了新页面，请允许此站点弹出窗口')
    return false
  }
  tab.opener = null
  tab.location.replace(href)
  return true
}

async function rememberHubActor() {
  try {
    await http.post('/console/ai/enter')
  } catch {
    /* 没记下人时延伟走演示人，不挡打开中台 */
  }
}

export async function openAiLaunch(appCode, replace = false, fallbackUrl = '') {
  await rememberHubActor()
  const tab = replace ? null : window.open('about:blank', '_blank')
  if (!replace && !tab) {
    ElMessage.warning('浏览器拦截了新页面，请允许此站点弹出窗口')
    return false
  }
  if (tab) tab.opener = null
  try {
    const launch = await http.post('/cloud-launch/issue', { appCode })
    const target = new URL('/gooci/enter', launch.publicOrigin)
    target.searchParams.set('code', launch.code)
    if (appCode !== 'AI_HUB') target.searchParams.set('fn', appCode)
    if (tab) tab.location.replace(target.href)
    else window.location.replace(target.href)
    return true
  } catch (error) {
    if (tab) tab.close()
    const fn = appCode === 'AI_HUB' ? '' : appCode
    if (fallbackUrl && openPublicModule(fallbackUrl, fn, replace)) {
      return true
    }
    throw error
  }
}

export function openPublicModule(url, fn = '', replace = false) {
  if (!url) {
    ElMessage.warning('当前环境中的此模块没有可用入口。')
    return false
  }
  let target
  try {
    target = new URL(url)
  } catch {
    ElMessage.error('模块入口配置无效')
    return false
  }
  const localHttp = target.protocol === 'http:' && ['localhost', '127.0.0.1', '::1'].includes(target.hostname)
  if ((!localHttp && target.protocol !== 'https:') || target.username || target.password) {
    ElMessage.error('模块入口必须是本机 http 或公网 HTTPS')
    return false
  }
  if (fn) target.searchParams.set('fn', fn)
  return openHref(target.href, replace)
}

export async function openYanweiLaunch(appCode, replace = false) {
  const entry = YANWEI_ENTRY[appCode]
  if (!entry) {
    ElMessage.warning('延伟入口未配置')
    return false
  }
  const tab = replace ? null : window.open('about:blank', '_blank')
  if (!replace && !tab) {
    ElMessage.warning('浏览器拦截了新页面，请允许此站点弹出窗口')
    return false
  }
  if (tab) tab.opener = null
  try {
    const launch = await http.post('/module-handoff/issue', { appCode })
    const issued = new URL(launch.href)
    const ticket = issued.searchParams.get('handoff')
    if (!ticket) throw new Error('缺少跳转票')
    const target = new URL('/yanwei/', window.location.origin)
    target.searchParams.set('entry', entry)
    target.searchParams.set('handoff', ticket)
    if (tab) tab.location.replace(target.href)
    else window.location.replace(target.href)
    return true
  } catch {
    if (tab) tab.close()
    ElMessage.error('无法打开延伟模块，请稍后重试')
    return false
  }
}

export async function openWorkbenchApp(app, replace = false) {
  if (app.canLaunch === false) {
    ElMessage.warning('当前账号没有该模块的访问权限')
    return false
  }
  if (AI_CODES.has(app.appCode)) {
    try {
      return await openAiLaunch(app.appCode, replace, app.publicUrl)
    } catch {
      return false
    }
  }
  if (YANWEI_CODES.has(app.appCode)) {
    return openYanweiLaunch(app.appCode, replace)
  }
  return openPublicModule(app.publicUrl, '', replace)
}
