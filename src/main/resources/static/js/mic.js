// Mikrofonumu dene: 5 saniye kaydeder, ses seviyesini gösterir, geri dinletir. Hiçbir şey sunucuya gitmez.
(function () {
    'use strict';
    var SECONDS = 5;
    var SILENT = 0.004; // bunun altı: mikrofondan ses gelmiyor
    var QUIET = 0.015;  // bunun altı: ses çok kısık
    var start = document.getElementById('mic-start');
    var live = document.getElementById('mic-live');
    var level = document.getElementById('mic-level');
    var count = document.getElementById('mic-count');
    var result = document.getElementById('mic-result');
    var audio = document.getElementById('mic-audio');
    var device = document.getElementById('mic-device');
    var audioUrl = null;

    // iPad kendini Mac gibi tanıtır; dokunmatik ekranından anlaşılır
    var ua = navigator.userAgent;
    var IOS = /iPhone|iPad|iPod/.test(ua) || (/Macintosh/.test(ua) && navigator.maxTouchPoints > 1);
    var HELP = IOS
        ? 'Adres çubuğundaki sayfa simgesine (ya da "aA") dokun → Web Sitesi Ayarları → Mikrofon → İzin Ver. '
            + 'Olmazsa Ayarlar → Uygulamalar → Safari → Mikrofon. Sonra sayfayı yenile.'
        : /Android/.test(ua)
            ? 'Ayarlar → Uygulamalar → Chrome → İzinler → Mikrofon → İzin ver. Sonra sayfayı yenile.'
            : 'Adres çubuğunun solundaki simgeye tıkla → Mikrofon → İzin ver. Sonra sayfayı yenile.';

    function show(kind, text) {
        result.className = 'alert alert-' + kind;
        result.textContent = text;
        result.hidden = false;
    }

    function done() {
        live.hidden = true;
        start.disabled = false;
        start.textContent = '🔁 Tekrar dene';
    }

    function failed(error) {
        var name = error && error.name;
        if (name === 'NotAllowedError' || name === 'SecurityError') {
            show('error', '❌ Mikrofon izni verilmemiş. ' + HELP);
        } else if (name === 'NotFoundError') {
            show('error', '❌ Bu cihazda mikrofon bulunamadı. Mikrofonlu kulaklık tak ya da başka bir cihaz dene.');
        } else {
            show('error', '❌ Mikrofon açılamadı. WhatsApp, Zoom gibi bir uygulama kullanıyor olabilir; kapatıp tekrar dene.');
        }
        done();
    }

    function judge(loudest) {
        if (loudest < SILENT) {
            show('error', '❌ İzin var ama mikrofondan ses gelmiyor. Bluetooth kulaklığı kapat, açık aramaları bitir, '
                + 'cihazı yeniden başlat ve tekrar dene. Yine olmazsa derse başka bir cihazdan gir.');
        } else if (loudest < QUIET) {
            show('warning', '⚠️ Sesin çok kısık geliyor. Mikrofona yaklaş, kılıf kapatıyorsa çıkar ve tekrar dene.');
        } else {
            show('ok', '✅ Mikrofonun çalışıyor. Aşağıdan kendini dinle. Derse girerken tekrar izin sorarsa İzin ver de.');
        }
    }

    function run(stream, context) {
        var analyser = context.createAnalyser();
        analyser.fftSize = 2048;
        context.createMediaStreamSource(stream).connect(analyser);
        var samples = new Float32Array(analyser.fftSize);
        var loudest = 0;
        var chunks = [];
        var recorder = null;
        try {
            recorder = window.MediaRecorder ? new MediaRecorder(stream) : null;
        } catch (e) { /* kayıt yoksa da seviye ölçülür */ }

        var label = stream.getAudioTracks()[0].label;
        device.textContent = 'Kullanılan mikrofon: ' + label;
        device.hidden = !label;
        live.hidden = false;
        var end = Date.now() + SECONDS * 1000;

        var timer = setInterval(function () {
            analyser.getFloatTimeDomainData(samples);
            var sum = 0;
            for (var i = 0; i < samples.length; i++) sum += samples[i] * samples[i];
            var volume = Math.sqrt(sum / samples.length);
            loudest = Math.max(loudest, volume);
            level.style.width = Math.min(100, Math.round(Math.sqrt(volume) * 200)) + '%';
            count.textContent = 'Konuş… ' + Math.max(0, Math.ceil((end - Date.now()) / 1000));
            if (Date.now() < end) return;
            clearInterval(timer);
            if (recorder && recorder.state !== 'inactive') recorder.stop(); else finish();
        }, 60);

        function finish() {
            stream.getTracks().forEach(function (t) { t.stop(); });
            context.close();
            if (chunks.length) {
                audioUrl = URL.createObjectURL(new Blob(chunks, { type: recorder.mimeType || chunks[0].type }));
                audio.src = audioUrl;
                audio.hidden = false;
            }
            judge(loudest);
            done();
        }

        if (recorder) {
            recorder.ondataavailable = function (e) { if (e.data && e.data.size) chunks.push(e.data); };
            recorder.onstop = finish;
            recorder.start();
        }
    }

    start.addEventListener('click', function () {
        var Context = window.AudioContext || window.webkitAudioContext;
        if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia || !Context) {
            show('error', '❌ Bu tarayıcı mikrofonu desteklemiyor. Sayfayı Safari ya da Chrome\'da aç.');
            return;
        }
        start.disabled = true;
        start.textContent = 'İzin bekleniyor…';
        result.hidden = true;
        audio.pause();
        audio.hidden = true;
        if (audioUrl) { URL.revokeObjectURL(audioUrl); audioUrl = null; }
        var context = new Context(); // Safari için dokunma anında açılmalı
        navigator.mediaDevices.getUserMedia({ audio: true }).then(function (stream) {
            return context.resume().then(function () {
                start.textContent = 'Dinleniyor…';
                run(stream, context);
            });
        }).catch(function (error) {
            context.close();
            failed(error);
        });
    });
})();
