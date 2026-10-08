// FurkanileMatematik service worker: telefon bildirimlerini gösterir.
// Kök dizinde durmalı ki bütün sayfaları kapsasın (scope "/").

self.addEventListener('install', () => self.skipWaiting());
self.addEventListener('activate', event => event.waitUntil(self.clients.claim()));

self.addEventListener('push', event => {
    let data = {};
    try {
        data = event.data ? event.data.json() : {};
    } catch (e) {
        data = { body: event.data ? event.data.text() : '' };
    }
    event.waitUntil(self.registration.showNotification(data.title || 'FurkanileMatematik', {
        body: data.body || '',
        icon: '/img/icon-192.png',
        badge: '/img/badge-96.png',
        tag: data.tag,
        data: { url: data.url || '/' }
    }));
});

// Bildirime dokununca: uygulama açıksa o pencereye geç, değilse yeni pencere aç
self.addEventListener('notificationclick', event => {
    event.notification.close();
    const url = new URL(event.notification.data.url || '/', self.location.origin).href;
    event.waitUntil(self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then(windows => {
        for (const client of windows) {
            if (new URL(client.url).origin === self.location.origin && 'navigate' in client) {
                return client.focus().then(c => c.navigate(url));
            }
        }
        return self.clients.openWindow(url);
    }));
});
