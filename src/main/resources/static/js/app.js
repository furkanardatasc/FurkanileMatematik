// FurkanileMatematik — küçük sayfa yardımcıları

(function () {
    'use strict';

    var MAX_SIDE = 1600;      // Telefondan gelen fotoğrafı bu boyuta küçült
    var JPEG_QUALITY = 0.85;
    var BROWSER_FRIENDLY = /^image\/(jpeg|png|webp)$/;

    function decode(file) {
        if (window.createImageBitmap) {
            return createImageBitmap(file).catch(function () { return decodeWithImg(file); });
        }
        return decodeWithImg(file);
    }

    function decodeWithImg(file) {
        return new Promise(function (resolve, reject) {
            var img = new Image();
            img.onload = function () { resolve(img); };
            img.onerror = reject;
            img.src = URL.createObjectURL(file);
        });
    }

    // Fotoğrafı küçültüp JPEG'e çevirir: yükleme hızlanır, iPhone HEIC dosyaları da her yerde görünür
    function compress(file) {
        return decode(file).then(function (image) {
            var scale = Math.min(1, MAX_SIDE / Math.max(image.width, image.height));
            var canvas = document.createElement('canvas');
            canvas.width = Math.round(image.width * scale);
            canvas.height = Math.round(image.height * scale);
            canvas.getContext('2d').drawImage(image, 0, 0, canvas.width, canvas.height);
            return new Promise(function (resolve) {
                canvas.toBlob(resolve, 'image/jpeg', JPEG_QUALITY);
            });
        }).then(function (blob) {
            if (!blob || (blob.size >= file.size && BROWSER_FRIENDLY.test(file.type))) {
                return file;
            }
            var name = file.name.replace(/\.[^.]+$/, '') + '.jpg';
            return new File([blob], name, { type: 'image/jpeg' });
        });
    }

    document.querySelectorAll('input[type=file][data-compress]').forEach(function (input) {
        input.addEventListener('change', function () {
            var file = input.files[0];
            var preview = input.dataset.preview && document.getElementById(input.dataset.preview);
            if (!file || file.type === 'application/pdf') { // PDF dekont olduğu gibi gönderilir
                if (preview) preview.hidden = true;
                return;
            }
            compress(file).catch(function () { return file; }).then(function (result) {
                if (result !== file && window.DataTransfer) {
                    var transfer = new DataTransfer();
                    transfer.items.add(result);
                    input.files = transfer.files;
                }
                if (preview) {
                    preview.src = URL.createObjectURL(input.files[0]);
                    preview.hidden = false;
                }
            });
        });
    });

    // Çift tıklamayla aynı sorunun iki kez gönderilmesini engelle
    document.querySelectorAll('form[data-once]').forEach(function (form) {
        form.addEventListener('submit', function () {
            var button = form.querySelector('button[type=submit]');
            if (button) {
                button.disabled = true;
                if (button.dataset.busyText) button.textContent = button.dataset.busyText;
            }
        });
    });

    document.querySelectorAll('form[data-confirm]').forEach(function (form) {
        form.addEventListener('submit', function (event) {
            if (!window.confirm(form.dataset.confirm)) event.preventDefault();
        });
    });

    // data-select-all="ad": aynı formda name="ad" olan bütün kutuları işaretler / kaldırır
    document.querySelectorAll('input[data-select-all]').forEach(function (all) {
        var boxes = Array.prototype.slice.call(
            all.form.querySelectorAll('input[type=checkbox][name="' + all.dataset.selectAll + '"]'));
        var sync = function () { all.checked = boxes.length > 0 && boxes.every(function (b) { return b.checked; }); };
        all.addEventListener('change', function () {
            boxes.forEach(function (b) { b.checked = all.checked; });
        });
        boxes.forEach(function (b) { b.addEventListener('change', sync); });
        sync();
    });

    document.querySelectorAll('select[data-autosubmit]').forEach(function (select) {
        select.addEventListener('change', function () { select.form.submit(); });
    });

    // data-copy: bir input'un değerini, data-copy-value: doğrudan verilen metni kopyalar
    document.querySelectorAll('[data-copy], [data-copy-value]').forEach(function (button) {
        button.addEventListener('click', function () {
            var field = button.dataset.copy && document.getElementById(button.dataset.copy);
            var text = button.dataset.copyValue || field.value;
            var done = function () {
                var original = button.textContent;
                button.textContent = 'Kopyalandı ✓';
                setTimeout(function () { button.textContent = original; }, 1500);
            };
            if (navigator.clipboard) {
                navigator.clipboard.writeText(text).then(done);
            } else {
                var temp = field || document.body.appendChild(Object.assign(document.createElement('textarea'), { value: text }));
                temp.select();
                document.execCommand('copy');
                if (temp !== field) temp.remove();
                done();
            }
        });
    });

    // Listede arama: <input data-filter="#liste"> yazdıkça data-filter-text'i tutmayan satırları gizler
    document.querySelectorAll('input[data-filter]').forEach(function (input) {
        var fold = function (s) { return s.toLocaleLowerCase('tr').normalize('NFD').replace(/[̀-ͯ]/g, '').replace(/ı/g, 'i'); };
        input.addEventListener('input', function () {
            var query = fold(input.value.trim());
            document.querySelectorAll(input.dataset.filter + ' [data-filter-text]').forEach(function (row) {
                row.hidden = query !== '' && fold(row.dataset.filterText).indexOf(query) === -1;
            });
        });
    });

    // Yapay zeka çalışırken sayfayı birkaç saniyede bir yenile
    if (document.querySelector("[data-ai-pending]")) {
        setTimeout(function () { window.location.reload(); }, 5000);
    }

    // Mesajlardaki $x^2$ gibi formülleri göster
    function renderMath(root) {
        if (!window.renderMathInElement) return;
        root.querySelectorAll('.math').forEach(function (el) {
            window.renderMathInElement(el, {
                delimiters: [
                    { left: '$$', right: '$$', display: true },
                    { left: '$', right: '$', display: false }
                ],
                throwOnError: false
            });
        });
    }
    renderMath(document);

    // ---------- Canlı güncelleme ----------
    // id'si ve data-live-key'i olan [data-live] alanları, sayfa arka planda yeniden alınarak güncellenir
    // (yeni mesaj, bildirim sayısı). Formlara dokunulmaz, yazılan mesaj kaybolmaz.
    // Sohbet sayfalarında (data-live="hizli") 5 sn'de bir, diğer sayfalarda 30 sn'de bir; sekme gizliyken hiç.
    var liveAreas = Array.prototype.slice.call(document.querySelectorAll('[data-live][id]'));
    if (liveAreas.length && window.fetch && window.DOMParser) {
        var fast = liveAreas.some(function (el) { return el.dataset.live === 'hizli'; });
        var busy = false;
        var refreshLive = function () {
            if (busy || document.hidden) return;
            busy = true;
            fetch(window.location.href, { credentials: 'same-origin', cache: 'no-store' })
                .then(function (response) {
                    return response.ok && !response.redirected ? response.text() : null;
                })
                .then(function (html) {
                    if (!html) return;
                    var fresh = new DOMParser().parseFromString(html, 'text/html');
                    liveAreas.forEach(function (el) {
                        var updated = fresh.getElementById(el.id);
                        if (!updated || updated.dataset.liveKey === el.dataset.liveKey) return;
                        var nearBottom = window.innerHeight + window.scrollY >= document.body.scrollHeight - 200;
                        el.innerHTML = updated.innerHTML;
                        el.dataset.liveKey = updated.dataset.liveKey;
                        renderMath(el);
                        if (el.dataset.live === 'hizli' && nearBottom) {
                            el.lastElementChild && el.lastElementChild.scrollIntoView({ block: 'end', behavior: 'smooth' });
                        }
                    });
                })
                .catch(function () { /* bağlantı yoksa sonraki denemede */ })
                .then(function () { busy = false; });
        };
        setInterval(refreshLive, fast ? 5000 : 30000);
        document.addEventListener('visibilitychange', function () { if (!document.hidden) refreshLive(); });
    }

    // ---------- Telefon bildirimleri (Web Push) ----------

    var pushSupported = 'serviceWorker' in navigator && 'PushManager' in window && 'Notification' in window;

    if ('serviceWorker' in navigator) {
        navigator.serviceWorker.register('/sw.js').catch(function () { /* https yoksa çalışmaz */ });
    }

    function csrfHeaders() {
        var token = document.querySelector('meta[name="csrf-token"]');
        var header = document.querySelector('meta[name="csrf-header"]');
        var headers = { 'Content-Type': 'application/json' };
        if (token && header) headers[header.content] = token.content;
        return headers;
    }

    function base64UrlToBytes(text) {
        var padded = (text + '===='.slice((text.length % 4) || 4)).replace(/-/g, '+').replace(/_/g, '/');
        var raw = atob(padded);
        var bytes = new Uint8Array(raw.length);
        for (var i = 0; i < raw.length; i++) bytes[i] = raw.charCodeAt(i);
        return bytes;
    }

    function sendSubscription(url, subscription) {
        return fetch(url, { method: 'POST', headers: csrfHeaders(), body: JSON.stringify(subscription) })
            .then(function (response) {
                if (!response.ok) throw new Error('Sunucu aboneliği kabul etmedi');
            });
    }

    function currentSubscription() {
        return navigator.serviceWorker.ready.then(function (reg) { return reg.pushManager.getSubscription(); });
    }

    // Ana sayfadaki "Bildirimleri aç" daveti: sadece henüz sorulmadıysa göster
    var prompt = document.querySelector('[data-push-prompt]');
    if (prompt && pushSupported && Notification.permission === 'default') {
        prompt.hidden = false;
    }

    // Bildirimler sayfasındaki aç/kapat ayarı
    var box = document.querySelector('[data-push]');
    if (box) {
        var status = box.querySelector('[data-push-status]');
        var enableButton = box.querySelector('[data-push-enable]');
        var disableButton = box.querySelector('[data-push-disable]');

        var show = function (text, canEnable, canDisable) {
            status.textContent = text;
            enableButton.hidden = !canEnable;
            disableButton.hidden = !canDisable;
        };

        var refresh = function () {
            if (!pushSupported) {
                show('Bu tarayıcı bildirimleri desteklemiyor. iPhone kullanıyorsan önce "Ana Ekrana Ekle" yap.', false, false);
                return;
            }
            if (Notification.permission === 'denied') {
                show('Bildirim izni engellenmiş. Tarayıcı ayarlarından bu site için izin verebilirsin.', false, false);
                return;
            }
            currentSubscription().then(function (subscription) {
                if (subscription) {
                    // Sunucunun kaydı güncel kalsın (ör. veritabanı yenilendiyse)
                    sendSubscription('/bildirimler/push', subscription).catch(function () {});
                    show('Açık ✓ Bu cihaza bildirim gelecek.', false, true);
                } else {
                    show('Kapalı. Açarsan yeni soru, cevap ve dersler bu cihaza bildirim olarak gelir.', true, false);
                }
            }).catch(function () {
                show('Bildirimler bu adreste çalışmıyor (https gerekli).', false, false);
            });
        };

        enableButton.addEventListener('click', function () {
            enableButton.disabled = true;
            Notification.requestPermission().then(function (permission) {
                if (permission !== 'granted') {
                    refresh();
                    return null;
                }
                return navigator.serviceWorker.ready.then(function (reg) {
                    return reg.pushManager.subscribe({
                        userVisibleOnly: true,
                        applicationServerKey: base64UrlToBytes(box.dataset.vapidKey)
                    });
                }).then(function (subscription) {
                    return sendSubscription('/bildirimler/push', subscription);
                }).then(refresh);
            }).catch(function () {
                show('Bildirim açılamadı. Sayfayı yenileyip tekrar dene.', true, false);
            }).finally(function () {
                enableButton.disabled = false;
            });
        });

        disableButton.addEventListener('click', function () {
            currentSubscription().then(function (subscription) {
                if (!subscription) return null;
                return sendSubscription('/bildirimler/push/iptal', subscription)
                    .then(function () { return subscription.unsubscribe(); });
            }).then(refresh);
        });

        refresh();
    }
})();
