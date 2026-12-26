// Görüntülü ders odası: Jitsi'yi (8x8) sayfaya gömer. Jitsi'nin kendi küçük düğmeleri gizli;
// mikrofon / kamera / ekran paylaşımı / çıkış için sayfadaki büyük düğmeler kullanılır.
// El kaldırma ve "söz ver" board.js'te (tahta ile aynı anlık kanaldan) yönetilir; window.liveVideo'yu kullanır.
(function () {
    'use strict';
    var box = document.getElementById('video');
    var controls = document.getElementById('video-controls');
    if (!box || !window.JitsiMeetExternalAPI) {
        var error = document.querySelector('[data-video-error]');
        if (error) error.hidden = false;
        if (controls) controls.querySelectorAll('button.vc').forEach(function (b) {
            if (b.id !== 'vc-hand') b.disabled = true;
        });
        return;
    }
    var api = new window.JitsiMeetExternalAPI(box.dataset.domain, {
        roomName: box.dataset.room,
        jwt: box.dataset.jwt || undefined,
        parentNode: box,
        width: '100%',
        height: '100%',
        lang: 'tr',
        userInfo: { displayName: box.dataset.name },
        configOverwrite: {
            prejoinConfig: { enabled: false },
            disableSelfView: false,
            // Telefonda "Jitsi uygulamasını indir" sayfası çıkmasın, tarayıcıda açılsın
            disableDeepLinking: true,
            startWithAudioMuted: false,
            startWithVideoMuted: false,
            disableInviteFunctions: true,
            enableWelcomePage: false,
            // Google Takvim eklentisi reklamı çıkmasın
            chromeExtensionBanner: null,
            // Jitsi'nin düğmelerinden sadece ⚙️ Ayarlar kalsın (mikrofon/kamera seçimi, "kendi görüntümü gizle"yi geri alma).
            // Diğer her şey sayfadaki büyük düğmelerde.
            toolbarButtons: ['settings'],
            toolbarConfig: { alwaysVisible: false },
            disableReactions: true,
            notifications: []
        },
        interfaceConfigOverwrite: {
            SHOW_JITSI_WATERMARK: false,
            SHOW_WATERMARK_FOR_GUESTS: false,
            MOBILE_APP_PROMO: false
        }
    });
    window.liveVideo = api;

    // Konuşan kişi değişince tek kişiyi büyütme: küçük çerçevede büyük görüntü boş kalıyor.
    // Herkes yan yana (döşeme) görünsün; ekran paylaşımı başlarsa Jitsi paylaşımı kendisi büyütür.
    function tileView() {
        api.executeCommand('setTileView', true);
    }
    api.addListener('videoConferenceJoined', tileView);
    api.addListener('participantJoined', tileView);

    // ---------- Düğmeler ----------
    var mic = document.getElementById('vc-mic');
    var cam = document.getElementById('vc-cam');
    var share = document.getElementById('vc-share');
    var leave = document.getElementById('vc-leave');

    function show(button, on, onText, offText, onIcon, offIcon) {
        if (!button) return; // öğrencide mikrofon düğmesi yok: mikrofonunu öğretmen yönetir
        button.classList.toggle('off', !on);
        button.classList.toggle('on', on && button === share);
        button.querySelector('.vc-t').textContent = on ? onText : offText;
        button.querySelector('.vc-i').textContent = on ? onIcon : offIcon;
    }

    function showMic(muted) {
        show(mic, !muted, 'Mikrofon açık', 'Mikrofon kapalı', '🎤', '🔇');
    }

    function showCam(muted) {
        show(cam, !muted, 'Kamera açık', 'Kamera kapalı', '📷', '🚫');
    }

    api.addListener('videoConferenceJoined', function () {
        [mic, cam, share].forEach(function (b) { if (b) b.disabled = false; });
        api.isAudioMuted().then(showMic);
        api.isVideoMuted().then(showCam);
    });
    api.addListener('audioMuteStatusChanged', function (e) {
        showMic(e.muted);
        keepStudentMicOpen(e.muted);
    });
    api.addListener('videoMuteStatusChanged', function (e) { showCam(e.muted); });
    api.addListener('screenSharingStatusChanged', function (e) {
        show(share, e.on, 'Paylaşımı durdur', 'Ekran paylaş', '🛑', '🖥️');
        if (!e.on) tileView();
    });

    // ---------- Sorun bildirme: ekranda Türkçe uyarı + sunucu günlüğüne kısa kayıt ----------
    var live = document.getElementById('live');
    var msg = document.getElementById('video-msg');
    var csrfToken = document.querySelector('meta[name="csrf-token"]');
    var csrfHeader = document.querySelector('meta[name="csrf-header"]');

    function report(event, detail) {
        if (!live) return;
        var headers = { 'Content-Type': 'application/json' };
        if (csrfToken && csrfHeader) headers[csrfHeader.content] = csrfToken.content;
        fetch(live.dataset.base + '/tani', {
            method: 'POST', headers: headers, credentials: 'same-origin',
            body: JSON.stringify({ event: event, detail: String(detail || '').slice(0, 300) })
        }).catch(function () { /* önemli değil */ });
    }

    function showMessage(text) {
        if (!msg) return;
        msg.textContent = text;
        msg.hidden = !text;
    }

    // iPad kendini Mac gibi tanıtır; dokunmatik ekranından anlaşılır
    var IOS = /iPhone|iPad|iPod/.test(navigator.userAgent)
        || (/Macintosh/.test(navigator.userAgent) && navigator.maxTouchPoints > 1);
    var PERMISSION_HELP = IOS
        ? ' iPhone ve iPad\'de: adres çubuğundaki sayfa simgesine (ya da "aA") dokun → Web Sitesi Ayarları → Mikrofon ve Kamera → İzin Ver. '
            + 'Olmazsa: Ayarlar → Uygulamalar → Safari → Mikrofon ve Kamera → İzin Ver. Sonra sayfayı yenile.'
        : /Android/.test(navigator.userAgent)
            ? ' Telefonda: Ayarlar → Uygulamalar → Chrome → İzinler → Mikrofon ve Kamera → İzin ver. Sonra sayfayı yenile.'
            : ' Bilgisayarda: adres çubuğundaki 🔒 kilide tıkla → Mikrofon ve Kamera → İzin ver. Sonra sayfayı yenile.';

    var failed = {};

    function deviceError(kind, error) {
        var type = (error && error.type) || '';
        report(kind + 'Error', type + ' ' + ((error && error.message) || ''));
        failed[kind] = true;
        var name = failed.mic && failed.camera ? 'Mikrofon ve kamera' : (kind === 'mic' ? 'Mikrofon' : 'Kamera');
        if (type.indexOf('permission') >= 0) {
            showMessage('⚠️ ' + name + ' izni verilmemiş.' + PERMISSION_HELP);
        } else if (type.indexOf('not_found') >= 0) {
            showMessage('⚠️ Bu cihazda ' + name.toLowerCase() + ' bulunamadı. Kulaklık takılıysa çıkarıp tekrar dene.');
        } else {
            showMessage('⚠️ ' + name + ' açılamadı. Başka bir uygulama (WhatsApp, Zoom…) kullanıyor olabilir; '
                + 'onu kapatıp sayfayı yenile.');
        }
    }

    api.addListener('micError', function (e) { deviceError('mic', e); });
    api.addListener('cameraError', function (e) { deviceError('camera', e); });
    api.addListener('errorOccurred', function (e) {
        var detail;
        try { detail = JSON.stringify(e && (e.error || e)); } catch (x) { detail = String(e); }
        report('errorOccurred', detail);
    });
    api.addListener('audioAvailabilityChanged', function (e) {
        report('mikrofonVarMi', e && e.available);
    });
    api.addListener('videoConferenceJoined', function () {
        Promise.all([api.isAudioAvailable(), api.isAudioMuted()]).then(function (r) {
            report('katildi', 'mikrofonVar=' + r[0] + ' sessiz=' + r[1] + ' ' + navigator.userAgent);
        }).catch(function () {});
    });

    // Mikrofonu aç/kapat; açılması istenip 2,5 sn sonra hâlâ kapalıysa nedenini göster.
    function setMic(on) {
        api.isAudioMuted().then(function (muted) {
            if (muted !== on) return; // zaten istenen durumda
            api.executeCommand('toggleAudio');
            if (!on) return;
            setTimeout(function () {
                Promise.all([api.isAudioMuted(), api.isAudioAvailable()]).then(function (r) {
                    if (!r[0]) { showMessage(''); return; }
                    report('mikrofonAcilamadi', 'mikrofonVar=' + r[1]);
                    showMessage(r[1]
                        ? '⚠️ Mikrofon açılamadı. Sayfayı yenileyip tekrar dene.' + PERMISSION_HELP
                        : '⚠️ Mikrofona ulaşılamıyor: izin verilmemiş ya da mikrofon yok.' + PERMISSION_HELP);
                }).catch(function () {});
            }, 2500);
        }).catch(function () {});
    }
    window.liveVideoSetMic = setMic;

    // Öğrencinin mikrofonu hep açık kalsın (öğretmen kapatmadıysa). Bir şey kapatırsa tekrar aç; döngüye girmesin diye seyrek.
    // window.liveVoiceWanted bu öğrencinin kendi durumudur (board.js): grup dersinde başka öğrencinin sessize alınması etkilemez.
    var isStudent = !mic;
    var lastReopen = 0;

    function keepStudentMicOpen(muted) {
        if (!isStudent || !muted || window.liveVoiceWanted === false) return;
        var now = Date.now();
        if (now - lastReopen < 5000) return;
        lastReopen = now;
        report('mikrofonKapandiTekrarAciliyor', '');
        setMic(true);
    }

    api.addListener('videoConferenceJoined', function () {
        if (isStudent) setMic(window.liveVoiceWanted !== false);
    });

    // Bağlantı teşhisi: ses ve görüntü gerçekten akıyor mu? (IP adresi yazılmaz, sadece sayılar ve bağlantı türü)
    function reportStats(label) {
        Promise.all([
            api.getConnectionStats ? api.getConnectionStats().catch(function () { return null; }) : null,
            api.isP2pActive ? api.isP2pActive().catch(function () { return null; }) : null,
            api.getParticipantsInfo ? Promise.resolve(api.getParticipantsInfo()).catch(function () { return []; }) : []
        ]).then(function (r) {
            var s = (r[0] && (r[0].stats || r[0])) || {};
            var transport = (s.transport || []).map(function (t) {
                return (t.p2p ? 'p2p' : 'sunucu') + '/' + t.type + '/' + (t.localCandidateType || '?') + '-' + (t.remoteCandidateType || '?');
            });
            report('baglanti-' + label, JSON.stringify({
                kisi: (r[2] || []).length,
                p2p: r[1],
                bitrate: s.bitrate,
                kayip: s.packetLoss,
                kalite: s.connectionQuality,
                yol: transport
            }));
        }).catch(function () {});
    }
    api.addListener('videoConferenceJoined', function () {
        [15, 45, 120].forEach(function (sec) {
            setTimeout(function () { reportStats(sec + 'sn'); }, sec * 1000);
        });
    });
    api.addListener('peerConnectionFailure', function (e) {
        var detail;
        try { detail = JSON.stringify(e); } catch (x) { detail = String(e); }
        report('baglantiKoptu', detail);
    });
    api.addListener('participantJoined', function () { setTimeout(function () { reportStats('biriGeldi'); }, 15000); });

    if (mic) mic.addEventListener('click', function () {
        api.isAudioMuted().then(function (muted) { setMic(muted); });
    });
    cam.addEventListener('click', function () { api.executeCommand('toggleVideo'); });
    share.addEventListener('click', function () { api.executeCommand('toggleShareScreen'); });

    // Çıkış: önce görüşmeden düzgünce ayrıl, sonra geri dön (ders öğretmen bitirene kadar açık kalır)
    leave.addEventListener('click', function (event) {
        event.preventDefault();
        var href = leave.href;
        try { api.dispose(); } catch (e) { /* zaten kapalı */ }
        window.location.href = href;
    });
    api.addListener('readyToClose', function () {
        window.location.href = box.dataset.back;
    });
})();
