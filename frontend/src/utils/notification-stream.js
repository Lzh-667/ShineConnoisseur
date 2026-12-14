/** 解析完整 SSE 帧，保留跨网络分片的尾部。 */
export function extractStates(buffer) {
  const frames=buffer.replace(/\r\n/g,'\n').split('\n\n')
  const rest=frames.pop()
  const states=[]
  for(const frame of frames) {
    const lines=frame.split('\n')
    if(!lines.some(line=>line==='event:notification-state' || line==='event: notification-state')) continue
    const data=lines.filter(line=>line.startsWith('data:')).map(line=>line.slice(5).trimStart()).join('\n')
    states.push(JSON.parse(data))
  }
  return {states,rest}
}

/** 使用请求头传递 Token；断线后退避重连，调用方仍保留普通查询补偿。 */
export function startNotificationStream(token,onState,onNew,fetcher=fetch) {
  let stopped=false, timer, controller, marker=null, delay=5000
  async function connect() {
    controller=new AbortController()
    try {
      const base=import.meta.env?.VITE_API_BASE_URL || '/api'
      const response=await fetcher(`${base}/messages/stream`,{
        headers:{Authorization:token,Accept:'text/event-stream'},signal:controller.signal,
      })
      if(response.status===401 || response.status===403) { stopped=true; return }
      if(!response.ok || !response.headers.get('content-type')?.includes('text/event-stream') || !response.body) throw Error('在线提示连接不可用')
      const reader=response.body.getReader(), decoder=new TextDecoder()
      let buffer=''
      try {
        while(!stopped) {
          const chunk=await reader.read()
          if(chunk.done) break
          buffer+=decoder.decode(chunk.value,{stream:true})
          if(buffer.length>65536) throw Error('在线提示数据超过上限')
          const parsed=extractStates(buffer); buffer=parsed.rest
          for(const state of parsed.states) {
            if(stopped) break
            delay=5000
            onState(state)
            const next=BigInt(String(state.lastMessageId))
            if(marker!==null && next>marker) onNew()
            marker=next
          }
        }
      } finally { await reader.cancel().catch(()=>{}); reader.releaseLock() }
    } catch { /* 原有轮询继续工作，在线连接单独重试。 */ }
    finally {
      if(!stopped) { timer=setTimeout(connect,delay); delay=Math.min(30000,delay*2) }
    }
  }
  connect()
  return ()=>{stopped=true;clearTimeout(timer);controller?.abort()}
}
