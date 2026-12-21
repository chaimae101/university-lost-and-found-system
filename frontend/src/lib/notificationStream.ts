import { Client } from '@stomp/stompjs'
import type { NotificationItem } from '../types/api'

function brokerUrl(): string {
  // The WebSocket shares the page origin, just like the REST API. In
  // production the reverse proxy forwards /api/v1/ws with upgrade headers.
  const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
  return `${protocol}//${window.location.host}/api/v1/ws`
}

export function connectNotificationStream(
  onNotification: (notification: NotificationItem) => void,
): () => void {
  const client = new Client({
    brokerURL: brokerUrl(),
    reconnectDelay: 5000,
    heartbeatIncoming: 10000,
    heartbeatOutgoing: 10000,
    debug: () => undefined,
  })

  client.onConnect = () => {
    client.subscribe('/user/queue/notifications', (message) => {
      try {
        onNotification(JSON.parse(message.body) as NotificationItem)
      } catch {
        // Polling remains authoritative if a malformed frame arrives.
      }
    })
  }

  client.activate()
  return () => {
    void client.deactivate()
  }
}
