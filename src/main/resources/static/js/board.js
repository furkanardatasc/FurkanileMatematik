// Canlı ders: ortak tahta (PDF/fotoğraf üstüne çizim) ve mesajlar.
// Sunucu her değişikliği sıra numaralı olay olarak tutar; /olaylar uzun beklemeli (long polling) çağrılır.
// Noktalar sayfa boyutuna göre 0..1 aralığında gönderilir, böylece her ekranda aynı yere düşer.
(function () {
    'use strict';

    var root = document.getElementById('live');
    if (!root) return;

    var base = root.dataset.base;
    var csrfToken = meta('csrf-token');
    var csrfHeader = meta('csrf-header');

    var stage = document.getElementById('board-stage');
    var pageEl = document.getElementById('board-page');
    var bg = document.getElementById('board-bg');
    var ink = document.getElementById('board-ink');
    var bgCtx = bg.getContext('2d');
    var inkCtx = ink.getContext('2d');
    var loading = document.getElementById('board-loading');
    var statusEl = document.getElementById('board-status');
    var pageLabel = document.getElementById('page-label');
    var docName = document.getElementById('doc-name');
    var chatList = document.getElementById('chat-list');
    var chatEmpty = document.getElementById('chat-empty');

    var WIDTHS = { 1: 0.0025, 2: 0.005, 4: 0.01 };
    var BLANK_ASPECT = 4 / 3;

    var me = null;
    var isTeacher = false;
    var canDraw = false;
    var seq = 0;
    var page = 1;
    var pageCount = 1;
    var doc = null;          // { name, kind, v }
    var pdfDoc = null;
    var docImage = null;
    var loadedDocKey = null;
    var aspect = BLANK_ASPECT;
    var strokes = {};        // id -> { id, by, page, color, width, tool, pts: [[x,y]...] }
    var order = [];
    var myStrokes = [];
    var tool = 'pen';
    var color = '#1f2937';
    var size = 2;
    var renderToken = 0;
    var pdfTask = null;      // süren pdf.js çizimi (yenisi başlamadan iptal edilir)
    var ended = false;

    // ---------- Sunucuyla konuşma ----------

    function meta(name) {
        var el = document.querySelector('meta[name="' + name + '"]');
        return el ? el.content : null;
    }

    var queue = Promise.resolve();

    /** POST'lar sırayla gider (çizgi parçaları karışmasın). */
    function post(path, body, isForm) {
        var task = function () {
            var headers = {};
            if (csrfHeader && csrfToken) headers[csrfHeader] = csrfToken;
            if (!isForm) headers['Content-Type'] = 'application/json';
            return fetch(base + path, {
                method: 'POST', credentials: 'same-origin', headers: headers,
                body: isForm ? body : JSON.stringify(body || {})
            }).then(function (response) {
                if (response.ok) return response.json();
                return response.json().catch(function () { return {}; }).then(function (data) {
                    throw new Error(data.error || 'Bağlantı hatası. Sayfayı yenile.');
                });
            });
        };
        var result = queue.then(task, task);
        queue = result.catch(function () {});
        return result;
    }

    function load() {
        return fetch(base + '/durum', { credentials: 'same-origin', cache: 'no-store' })
            .then(function (r) {
                if (!r.ok) throw new Error('durum');
                return r.json();
            })
            .then(applySnapshot);
    }

    function poll() {
        if (ended) return;
        fetch(base + '/olaylar?since=' + seq, { credentials: 'same-origin', cache: 'no-store' })
            .then(function (r) {
                if (r.status === 400 || r.status === 404) return { closed: true };
                if (!r.ok) throw new Error('olaylar');
                return r.json();
            })
            .then(function (data) {
                if (data.closed) { endLesson(); return null; }
                if (data.reset) return load();
                (data.events || []).forEach(applyEvent);
                return null;
            })
            .then(function () { poll(); })
            .catch(function () { setTimeout(poll, 3000); });
    }

    // ---------- Durum ----------

    function applySnapshot(s) {
        me = s.me;
        isTeacher = s.teacher;
        seq = s.seq;
        page = s.page;
        pageCount = s.pageCount;
        canDraw = s.canDraw;
        strokes = {};
        order = [];
        myStrokes = [];
        (s.strokes || []).forEach(function (st) {
            strokes[st.id] = st;
            order.push(st.id);
            if (st.by === me) myStrokes.push(st.id);
        });
        chatList.querySelectorAll('.chat-msg').forEach(function (el) { el.remove(); });
        (s.chat || []).forEach(addChat);
        setDoc(s.doc);
        applyStudents(s.students || [], null, 'snapshot');
        updatePermissionUi();
        if (s.closed) endLesson();
    }

    function applyEvent(e) {
        seq = e.seq;
        switch (e.type) {
            case 'stroke': {
                if (e.by === me) return; // kendi çizgimizi zaten çizdik
                var st = strokes[e.id];
                var from;
                if (!st) {
                    st = { id: e.id, by: e.by, page: e.page, color: e.color, width: e.width, tool: e.tool, pts: [] };
                    strokes[e.id] = st;
                    order.push(e.id);
                    from = 0;
                } else {
                    from = st.pts.length;
                }
                Array.prototype.push.apply(st.pts, e.pts);
                if (st.page === page) drawStroke(st, from);
                break;
            }
            case 'remove':
                forget(e.id);
                redrawInk();
                break;
            case 'clear':
                order.slice().forEach(function (id) { if (strokes[id].page === e.page) forget(id); });
                if (e.page === page) redrawInk();
                break;
            case 'page':
                page = e.page;
                renderPage();
                break;
            case 'pages':
                pageCount = e.pageCount;
                page = e.page;
                renderPage();
                break;
            case 'doc':
                strokes = {};
                order = [];
                myStrokes = [];
                page = e.page;
                pageCount = e.pageCount;
                setDoc(e.doc);
                break;
            // Öğrenci durumları (izin, el, ses, yeni öğrenci): olay bütün öğrencilerin güncel listesini taşır
            case 'perm':
            case 'hand':
            case 'voice':
            case 'students':
                applyStudents(e.students || [], e.student, e.type);
                break;
            case 'chat':
                addChat(e.msg);
                break;
            case 'closed':
                endLesson();
                break;
        }
    }

    function forget(id) {
        delete strokes[id];
        order = order.filter(function (x) { return x !== id; });
        myStrokes = myStrokes.filter(function (x) { return x !== id; });
    }

    // ---------- Belge ve sayfa çizimi ----------

    function setDoc(newDoc) {
        doc = newDoc;
        var key = doc ? doc.kind + ':' + doc.v : null;
        docName.textContent = doc ? '📄 ' + doc.name : '';
        var closeBtn = document.getElementById('doc-close');
        if (closeBtn) closeBtn.hidden = !doc;
        var addBtn = document.getElementById('page-add');
        if (addBtn) addBtn.hidden = !!doc;
        if (key === loadedDocKey) { renderPage(); return; }
        loadedDocKey = key;
        pdfDoc = null;
        docImage = null;
        if (!doc) { renderPage(); return; }
        var url = base + '/belge?v=' + doc.v;
        loading.hidden = false;
        watchDocLoad(key, url);
        if (doc.kind === 'pdf') {
            docStage = 'pdfjs-bekleniyor';
            whenPdfJs(function (pdfjs) {
                docStage = 'pdf-indiriliyor';
                pdfjs.getDocument({ url: url, withCredentials: true }).promise.then(function (pdf) {
                    if (loadedDocKey !== key) return;
                    docStage = 'sayfa-ciziliyor';
                    pdfDoc = pdf;
                    if (isTeacher && pdf.numPages !== pageCount) {
                        post('/sayfa-sayisi', { page: pdf.numPages }).catch(showError);
                    }
                    renderPage();
                }, function (error) {
                    reportDoc('belgeHata', 'pdf: ' + (error && (error.name + ' ' + error.message)));
                    showError(new Error('PDF açılamadı.')); loading.hidden = true;
                });
            });
        } else {
            var img = new Image();
            img.onload = function () {
                if (loadedDocKey !== key) return;
                docImage = img;
                renderPage();
            };
            img.onerror = function () { reportDoc('belgeHata', 'foto'); showError(new Error('Fotoğraf açılamadı.')); loading.hidden = true; };
            img.src = url;
        }
    }

    // Belge yüklenirken sorun olursa sunucu kaydına not düşer (cihaz bilgisiyle), yavaşsa ayrı açma bağlantısı gösterir.
    function reportDoc(event, detail) {
        var headers = { 'Content-Type': 'application/json' };
        if (csrfHeader && csrfToken) headers[csrfHeader] = csrfToken;
        fetch(base + '/tani', { method: 'POST', credentials: 'same-origin', headers: headers,
            body: JSON.stringify({ event: event, detail: deviceName() + ' ' + String(detail || '').slice(0, 200) })
        }).catch(function () {});
    }
    function deviceName() {
        var m = navigator.userAgent.match(/iPhone OS [\d_]+|iPad|Android [\d.]+|Windows NT [\d.]+|Mac OS X [\d_]+/);
        return (m ? m[0] : 'cihaz?') + (/CriOS|Chrome/.test(navigator.userAgent) ? ' Chrome' : / Safari\//.test(navigator.userAgent) ? ' Safari' : '');
    }
    var docStage = '';
    var docStarted = 0;
    function watchDocLoad(key, url) {
        docStarted = Date.now();
        clearTimeout(watchDocLoad.timer);
        loading.textContent = 'Yükleniyor…';
        watchDocLoad.timer = setTimeout(function () {
            if (loadedDocKey !== key || loading.hidden) return;
            reportDoc('belgeYavas', 'asama=' + docStage + ' pdfjs=' + !!window.pdfjsLib);
            loading.textContent = 'Yükleniyor… Görünmüyorsa: ';
            var link = document.createElement('a');
            link.href = url;
            link.target = '_blank';
            link.rel = 'noopener';
            link.textContent = 'belgeyi ayrı sayfada aç';
            loading.appendChild(link);
        }, 15000);
    }
    function docShown() {
        loading.hidden = true;
        clearTimeout(watchDocLoad.timer);
        if (docStarted && !isTeacher) {
            reportDoc('belgeAcildi', 'sure=' + Math.round((Date.now() - docStarted) / 1000) + 'sn');
            docStarted = 0;
        }
    }

    function whenPdfJs(callback) {
        if (window.pdfjsLib) {
            window.pdfjsLib.GlobalWorkerOptions.workerSrc =
                'https://cdnjs.cloudflare.com/ajax/libs/pdf.js/3.11.174/pdf.worker.min.js';
            callback(window.pdfjsLib);
        } else {
            setTimeout(function () { whenPdfJs(callback); }, 200);
        }
    }

    /** Sayfanın kutusunu ekrana sığdırır, arka planı (belge/kareli kâğıt) ve çizgileri yeniden çizer. */
    function renderPage() {
        pageLabel.textContent = page + ' / ' + pageCount;
        var token = ++renderToken;
        var previous = pdfTask ? pdfTask.promise.catch(function () {}) : Promise.resolve();
        if (pdfTask) { pdfTask.cancel(); pdfTask = null; }
        var pdfForPage = pdfDoc;
        previous.then(function () {
            return pdfForPage ? pdfForPage.getPage(Math.min(page, pdfForPage.numPages)) : null;
        }).then(function (pdfPage) {
            if (token !== renderToken) return;
            if (pdfPage) {
                var vp1 = pdfPage.getViewport({ scale: 1 });
                aspect = vp1.width / vp1.height;
            } else if (docImage) {
                aspect = docImage.naturalWidth / docImage.naturalHeight;
            } else {
                aspect = BLANK_ASPECT;
            }
            sizeCanvases();
            if (pdfPage) {
                var scale = bg.width / pdfPage.getViewport({ scale: 1 }).width;
                bgCtx.fillStyle = '#fff';
                bgCtx.fillRect(0, 0, bg.width, bg.height);
                pdfTask = pdfPage.render({ canvasContext: bgCtx, viewport: pdfPage.getViewport({ scale: scale }) });
                pdfTask.promise.then(docShown, function (error) {
                    if (error && error.name === 'RenderingCancelledException') return; // yenisi çiziliyor
                    reportDoc('belgeHata', 'cizim: ' + (error && (error.name + ' ' + error.message)));
                    showError(new Error('Sayfa çizilemedi. Sayfayı yenile.'));
                    loading.hidden = true;
                });
            } else if (docImage) {
                bgCtx.fillStyle = '#fff';
                bgCtx.fillRect(0, 0, bg.width, bg.height);
                bgCtx.drawImage(docImage, 0, 0, bg.width, bg.height);
                docShown();
            } else {
                drawGrid();
                loading.hidden = !doc;
            }
            redrawInk();
        });
    }

    function sizeCanvases() {
        var dpr = Math.min(window.devicePixelRatio || 1, 2);
        var maxW = stage.clientWidth;
        var maxH = Math.max(240, window.innerHeight - 190);
        var w = maxW;
        var h = w / aspect;
        if (h > maxH) { h = maxH; w = h * aspect; }
        pageEl.style.width = w + 'px';
        pageEl.style.height = h + 'px';
        [bg, ink].forEach(function (c) {
            c.width = Math.round(w * dpr);
            c.height = Math.round(h * dpr);
            c.style.width = w + 'px';
            c.style.height = h + 'px';
        });
    }

    function drawGrid() {
        bgCtx.fillStyle = '#fff';
        bgCtx.fillRect(0, 0, bg.width, bg.height);
        var step = bg.width / 32;
        bgCtx.strokeStyle = '#e5eaf3';
        bgCtx.lineWidth = Math.max(1, bg.width / 1600);
        bgCtx.beginPath();
        for (var x = step; x < bg.width; x += step) { bgCtx.moveTo(x, 0); bgCtx.lineTo(x, bg.height); }
        for (var y = step; y < bg.height; y += step) { bgCtx.moveTo(0, y); bgCtx.lineTo(bg.width, y); }
        bgCtx.stroke();
    }

    function redrawInk() {
        inkCtx.clearRect(0, 0, ink.width, ink.height);
        order.forEach(function (id) {
            var st = strokes[id];
            if (st && st.page === page) drawStroke(st, 0);
        });
    }

    /** Çizginin from'dan sonraki parçasını çizer (from > 0 ise önceki noktadan devam eder). */
    function drawStroke(st, from) {
        var pts = st.pts;
        if (!pts.length || from >= pts.length) return;
        var W = ink.width, H = ink.height;
        inkCtx.save();
        inkCtx.lineCap = 'round';
        inkCtx.lineJoin = 'round';
        inkCtx.lineWidth = Math.max(1, st.width * W);
        if (st.tool === 'eraser') {
            inkCtx.globalCompositeOperation = 'destination-out';
            inkCtx.strokeStyle = '#000';
        } else {
            inkCtx.globalCompositeOperation = st.tool === 'marker' ? 'multiply' : 'source-over';
            inkCtx.globalAlpha = st.tool === 'marker' ? 0.35 : 1;
            inkCtx.strokeStyle = st.color;
        }
        inkCtx.beginPath();
        var start = from > 0 ? from - 1 : 0;
        inkCtx.moveTo(pts[start][0] * W, pts[start][1] * H);
        if (pts.length === 1) {
            inkCtx.lineTo(pts[0][0] * W + 0.01, pts[0][1] * H);
        }
        for (var i = start + 1; i < pts.length; i++) {
            inkCtx.lineTo(pts[i][0] * W, pts[i][1] * H);
        }
        inkCtx.stroke();
        inkCtx.restore();
    }

    // ---------- Kendi çizimimiz ----------

    var current = null;
    var pending = [];
    var flushTimer = null;

    function pointFrom(event) {
        var rect = ink.getBoundingClientRect();
        var x = (event.clientX - rect.left) / rect.width;
        var y = (event.clientY - rect.top) / rect.height;
        return [Math.round(Math.min(1.05, Math.max(-0.05, x)) * 10000) / 10000,
            Math.round(Math.min(1.05, Math.max(-0.05, y)) * 10000) / 10000];
    }

    function strokeWidth() {
        if (tool === 'eraser') return 0.03;
        if (tool === 'marker') return WIDTHS[size] * 4;
        return WIDTHS[size];
    }

    ink.addEventListener('pointerdown', function (event) {
        if (!canDraw || ended || event.button > 0) return;
        event.preventDefault();
        ink.setPointerCapture(event.pointerId);
        var id = me + '-' + Date.now().toString(36) + '-' + Math.random().toString(36).slice(2, 7);
        current = { id: id, by: me, page: page, color: color, width: strokeWidth(), tool: tool, pts: [pointFrom(event)] };
        strokes[id] = current;
        order.push(id);
        myStrokes.push(id);
        pending = [current.pts[0]];
        drawStroke(current, 0);
        flushTimer = setInterval(flush, 90);
    });

    ink.addEventListener('pointermove', function (event) {
        if (!current) return;
        event.preventDefault();
        var events = event.getCoalescedEvents ? event.getCoalescedEvents() : [event];
        var from = current.pts.length;
        events.forEach(function (e) {
            var p = pointFrom(e);
            var last = current.pts[current.pts.length - 1];
            if (Math.abs(p[0] - last[0]) + Math.abs(p[1] - last[1]) < 0.0015) return;
            current.pts.push(p);
            pending.push(p);
        });
        drawStroke(current, from);
    });

    function finish() {
        if (!current) return;
        flush();
        clearInterval(flushTimer);
        current = null;
    }

    ink.addEventListener('pointerup', finish);
    ink.addEventListener('pointercancel', finish);
    ink.addEventListener('lostpointercapture', finish);

    function flush() {
        if (!current || !pending.length) return;
        var st = current;
        var chunk = { id: st.id, page: st.page, color: st.color, width: st.width, tool: st.tool, pts: pending };
        pending = [];
        post('/cizgi', chunk).catch(function (error) {
            forget(st.id);
            redrawInk();
            showError(error);
        });
    }

    // ---------- Araçlar ----------

    function pick(selector, attr, callback) {
        document.querySelectorAll(selector).forEach(function (button) {
            button.addEventListener('click', function () {
                document.querySelectorAll(selector).forEach(function (b) { b.classList.remove('active'); });
                button.classList.add('active');
                callback(button.getAttribute(attr));
            });
        });
    }
    pick('[data-tool]', 'data-tool', function (v) { tool = v; });
    pick('[data-color]', 'data-color', function (v) {
        color = v;
        if (tool === 'eraser') {
            tool = 'pen';
            document.querySelectorAll('[data-tool]').forEach(function (b) {
                b.classList.toggle('active', b.dataset.tool === 'pen');
            });
        }
    });
    pick('[data-size]', 'data-size', function (v) { size = Number(v); });

    document.getElementById('undo').addEventListener('click', function () {
        var id = myStrokes.pop();
        if (!id) return;
        forget(id);
        redrawInk();
        post('/geri-al', { id: id }).catch(showError);
    });

    on('clear-page', 'click', function () {
        if (window.confirm('Bu sayfadaki bütün çizimler silinsin mi?')) post('/temizle', { page: page }).catch(showError);
    });
    on('page-prev', 'click', function () { if (page > 1) post('/sayfa', { page: page - 1 }).catch(showError); });
    on('page-next', 'click', function () { if (page < pageCount) post('/sayfa', { page: page + 1 }).catch(showError); });
    on('page-add', 'click', function () { post('/bos-sayfa').catch(showError); });
    on('allow-student', 'change', function (event) {
        var allowed = event.target.checked;
        post('/izin', { allowed: allowed }).then(function () {
            updateStudents(null, function (s) { s.canDraw = allowed; });
        }).catch(function (error) {
            event.target.checked = !allowed;
            showError(error);
        });
    });
    on('doc-upload', 'change', function (event) {
        var file = event.target.files[0];
        if (!file) return;
        var form = new FormData();
        form.append('file', file);
        loading.hidden = false;
        post('/belge', form, true).catch(function (error) { loading.hidden = true; showError(error); });
        event.target.value = '';
    });
    on('doc-choose', 'change', function (event) {
        var value = event.target.value;
        if (!value) return;
        loading.hidden = false;
        post('/belge-sec', { fileId: Number(value) }).catch(function (error) { loading.hidden = true; showError(error); });
        event.target.value = '';
    });
    on('doc-close', 'click', function () {
        if (window.confirm('Belge kapatılsın mı? Üstündeki çizimler de silinir.')) post('/belge-kapat').catch(showError);
    });

    function on(id, type, handler) {
        var el = document.getElementById(id);
        if (el) el.addEventListener(type, handler);
    }

    function updatePermissionUi() {
        document.getElementById('board-tools').classList.toggle('disabled', !canDraw);
        ink.classList.toggle('drawable', canDraw);
        if (!isTeacher) {
            statusEl.hidden = false;
            statusEl.textContent = canDraw
                ? '✏️ Öğretmenin izin verdi: sen de yazıp çizebilirsin.'
                : '👀 Öğretmenin izin verince sen de yazıp çizebilirsin.';
            statusEl.classList.toggle('ok', canDraw);
        }
    }

    var errorTimer = null;
    function showError(error) {
        showStatus('⚠️ ' + (error && error.message ? error.message : 'Bir hata oldu.'), 'error');
    }

    function showStatus(text, cssClass) {
        statusEl.hidden = false;
        statusEl.textContent = text;
        statusEl.classList.remove('error', 'ok');
        statusEl.classList.add(cssClass);
        clearTimeout(errorTimer);
        errorTimer = setTimeout(function () {
            statusEl.classList.remove('error', 'ok');
            if (isTeacher) statusEl.hidden = true; else updatePermissionUi();
        }, 5000);
    }

    // ---------- Mesajlar ----------

    function addChat(msg) {
        if (chatEmpty) chatEmpty.hidden = true;
        var item = document.createElement('div');
        item.className = 'chat-msg' + (msg.by === me ? ' mine' : '');
        var head = document.createElement('div');
        head.className = 'chat-head small muted';
        var time = new Date(msg.at);
        head.textContent = msg.author + ' · ' + String(time.getHours()).padStart(2, '0') + ':'
            + String(time.getMinutes()).padStart(2, '0');
        var body = document.createElement('div');
        body.className = 'chat-text';
        body.textContent = msg.text;
        item.appendChild(head);
        item.appendChild(body);
        chatList.appendChild(item);
        chatList.scrollTop = chatList.scrollHeight;
    }

    document.getElementById('chat-form').addEventListener('submit', function (event) {
        event.preventDefault();
        var input = document.getElementById('chat-input');
        var text = input.value.trim();
        if (!text) return;
        input.value = '';
        post('/mesaj', { text: text }).catch(function (error) {
            input.value = text;
            showError(error);
        });
    });

    function endLesson() {
        if (ended) return;
        ended = true;
        canDraw = false;
        document.getElementById('live-ended').hidden = false;
    }

    // ---------- Öğrenciler: el kaldırma, ses ve çizme izni ----------
    // Derste bir ya da birkaç öğrenci olabilir. Her öğrencinin mikrofonu hep açık; öğretmen istediğini sessize alır.
    // Sunucu her değişiklikte bütün öğrencilerin durumunu gönderir: [{ id, name, handUp, handOrder, muted, canDraw }]

    var handBtn = document.getElementById('vc-hand');
    var voiceStatus = document.getElementById('voice-status');
    var voiceBtn = document.getElementById('student-voice');
    var handList = document.getElementById('hand-list');
    var voiceList = document.getElementById('voice-list');
    var voiceAll = document.getElementById('voice-all');
    var voiceNote = document.getElementById('voice-note');
    var drawList = document.getElementById('draw-list');
    var allowLabel = document.getElementById('allow-student-label');
    var liveTitle = document.getElementById('live-title');
    var students = [];
    var handUp = false;        // öğrenci: kendi eli kalkık mı
    var studentMuted = false;  // öğrenci: kendisi sessizde mi
    var handKey = null;

    function applyStudents(list, target, kind) {
        students = list;
        if (isTeacher) {
            renderTeacherPanel();
            return;
        }
        // Öğrenci: sadece kendi durumuna bakar (başka öğrencinin sessize alınması onu etkilemez)
        var mine = null;
        students.forEach(function (s) { if (s.id === me) mine = s; });
        mine = mine || { handUp: false, muted: false, canDraw: false };
        var could = canDraw;
        canDraw = !!mine.canDraw;
        if (kind !== 'snapshot' && could !== canDraw) updatePermissionUi();
        showHand(mine.handUp);
        var forMe = target === null || target === undefined || target === me;
        if (kind === 'snapshot') {
            applyOwnVoice(mine.muted, false);
        } else if (kind === 'voice' && forMe) {
            applyOwnVoice(mine.muted, true);
        } else if (!!mine.muted !== studentMuted) {
            applyOwnVoice(mine.muted, false);
        }
    }

    function showHand(up) {
        handUp = !!up;
        if (handBtn) {
            handBtn.classList.toggle('on', handUp);
            handBtn.querySelector('.vc-t').textContent = handUp ? 'Elini indir' : 'El kaldır';
        }
    }

    // Öğrencinin ekranı: görüntü tarafı (video.js) bu öğrencinin kendi durumuna göre mikrofonu açık/kapalı tutar
    function applyOwnVoice(muted, announce) {
        studentMuted = !!muted;
        window.liveVoiceWanted = !studentMuted;
        if (window.liveVideoSetMic) window.liveVideoSetMic(!studentMuted);
        if (!voiceStatus || !announce) return;
        voiceStatus.textContent = !studentMuted ? '🔊 Söz sende, konuşabilirsin.'
            : '🔇 Öğretmenin seni sessize aldı. Konuşmak istersen ✋ El kaldır\'a bas.';
        voiceStatus.hidden = false;
        clearTimeout(applyOwnVoice.timer);
        applyOwnVoice.timer = setTimeout(function () { voiceStatus.hidden = true; }, 8000);
    }

    if (handBtn) handBtn.addEventListener('click', function () {
        var up = !handUp;
        showHand(up);
        post('/el', { up: up }).catch(function (error) { showHand(!up); showError(error); });
    });

    // ----- Öğretmen paneli -----

    function element(tag, className, text) {
        var el = document.createElement(tag);
        if (className) el.className = className;
        if (text) el.textContent = text;
        return el;
    }

    function button(className, text, onClick) {
        var b = element('button', className, text);
        b.type = 'button';
        b.addEventListener('click', function () {
            b.disabled = true;
            onClick().catch(showError).then(function () { b.disabled = false; });
        });
        return b;
    }

    /** İstek başarılı olunca beklemeden ekranı günceller (sunucunun olayı da birazdan gelir). */
    function updateStudents(studentId, change) {
        students.forEach(function (s) { if (studentId === null || s.id === studentId) change(s); });
        if (isTeacher) renderTeacherPanel();
    }

    function setVoice(studentId, on) {
        var body = { on: on };
        if (studentId !== null) body.student = studentId;
        return post('/soz', body).then(function () {
            updateStudents(studentId, function (s) { s.muted = !on; if (on) s.handUp = false; });
        });
    }

    function lowerHand(studentId) {
        return post('/el', { up: false, student: studentId }).then(function () {
            updateStudents(studentId, function (s) { s.handUp = false; });
        });
    }

    function setDraw(studentId, allowed) {
        return post('/izin', { allowed: allowed, student: studentId }).then(function () {
            updateStudents(studentId, function (s) { s.canDraw = allowed; });
        });
    }

    function renderTeacherPanel() {
        var group = students.length > 1;
        var allMuted = students.length > 0 && students.every(function (s) { return s.muted; });
        var drawing = students.filter(function (s) { return s.canDraw; }).length;

        if (liveTitle && students.length) {
            liveTitle.textContent = students.map(function (s) { return s.name; }).join(', ');
        }

        // El kaldıranlar: önce kaldıran üstte; her biri için "Söz ver" (sesi açılır) ya da "Kapat"
        if (handList) {
            var raised = students.filter(function (s) { return s.handUp; })
                .sort(function (a, b) { return a.handOrder - b.handOrder; });
            var key = raised.map(function (s) { return s.id; }).join(',');
            if (key !== handKey) { // aynıysa yeniden çizme (uyarı tekrar yanıp sönmesin)
                handKey = key;
                handList.textContent = '';
                raised.forEach(function (s) {
                    var row = element('div', 'hand-alert');
                    var label = element('span', null, '✋ ');
                    label.appendChild(element('strong', null, s.name));
                    label.appendChild(document.createTextNode(' söz istiyor'));
                    var actions = element('span', 'hand-actions');
                    actions.appendChild(button('btn btn-primary', '✅ Söz ver', function () { return setVoice(s.id, true); }));
                    actions.appendChild(button('btn', '✖ Kapat', function () { return lowerHand(s.id); }));
                    row.appendChild(label);
                    row.appendChild(actions);
                    handList.appendChild(row);
                });
            }
        }

        // Ses: tek öğrencide tek düğme; grupta öğrenci başına düğme ve herkes için iki düğme
        if (voiceBtn) {
            voiceBtn.hidden = group;
            voiceBtn.textContent = allMuted ? '🔊 Öğrencinin sesini aç' : '🔇 Öğrenciyi sessize al';
            voiceBtn.classList.toggle('btn-primary', allMuted);
        }
        if (voiceAll) voiceAll.hidden = !group;
        if (voiceNote) voiceNote.textContent = group
            ? 'Öğrencilerin mikrofonu hep açık; istediğinde buradan kapatıp açarsın.'
            : 'Öğrencinin mikrofonu hep açık; istediğinde buradan kapatıp açarsın.';
        if (voiceList) {
            voiceList.hidden = !group;
            voiceList.textContent = '';
            if (group) students.forEach(function (s) {
                var item = element('li');
                item.appendChild(element('span', 'grow', (s.muted ? '🔇 ' : '🎤 ') + s.name));
                var toggle = button('btn small' + (s.muted ? ' btn-primary' : ''), s.muted ? '🔊 Sesini aç' : '🔇 Sessize al',
                    function () { return setVoice(s.id, s.muted); });
                item.appendChild(toggle);
                voiceList.appendChild(item);
            });
        }

        // Çizme izni: tek öğrencide sadece anahtar; grupta anahtar herkes için, altında öğrenci başına kutu
        var allow = document.getElementById('allow-student');
        if (allow) {
            allow.checked = students.length > 0 && drawing === students.length;
            allow.indeterminate = drawing > 0 && drawing < students.length;
        }
        if (allowLabel) allowLabel.textContent = group ? 'Öğrenciler de yazıp çizebilsin' : 'Öğrenci de yazıp çizebilsin';
        if (drawList) {
            drawList.hidden = !group;
            drawList.textContent = '';
            if (group) students.forEach(function (s) {
                var label = element('label', 'check');
                var box = element('input');
                box.type = 'checkbox';
                box.checked = !!s.canDraw;
                box.addEventListener('change', function () {
                    var allowed = box.checked;
                    box.disabled = true;
                    setDraw(s.id, allowed).catch(function (error) { box.checked = !allowed; showError(error); })
                        .then(function () { box.disabled = false; });
                });
                label.appendChild(box);
                label.appendChild(element('span', null, s.name));
                drawList.appendChild(label);
            });
        }
    }

    if (voiceBtn) voiceBtn.addEventListener('click', function () {
        var on = students.length > 0 && students.every(function (s) { return s.muted; }); // sessizse aç, açıksa kapat
        voiceBtn.disabled = true;
        setVoice(null, on).catch(showError).then(function () { voiceBtn.disabled = false; });
    });
    on('mute-all', 'click', function (event) {
        event.target.disabled = true;
        setVoice(null, false).catch(showError).then(function () { event.target.disabled = false; });
    });
    on('unmute-all', 'click', function (event) {
        event.target.disabled = true;
        setVoice(null, true).catch(showError).then(function () { event.target.disabled = false; });
    });

    // Ders sürerken öğrenci ekleme: öğrenciye bildirim gider, panel "students" olayıyla güncellenir
    on('add-student-btn', 'click', function (event) {
        var select = document.getElementById('add-student-select');
        var id = Number(select.value);
        if (!id) { showError(new Error('Eklemek için bir öğrenci seç.')); return; }
        var btn = event.currentTarget;
        btn.disabled = true;
        post('/ogrenci-ekle', { studentId: id }).then(function (data) {
            var option = select.querySelector('option[value="' + id + '"]');
            if (option) option.remove();
            select.value = '';
            if (select.options.length <= 1) document.getElementById('add-student').hidden = true;
            showStatus('✅ ' + data.name + ' derse eklendi, bildirim gitti.', 'ok');
        }).catch(showError).then(function () { btn.disabled = false; });
    });

    // ---------- Başlat ----------

    var resizeTimer = null;
    var lastSize = { w: window.innerWidth, h: window.innerHeight };
    window.addEventListener('resize', function () {
        clearTimeout(resizeTimer);
        resizeTimer = setTimeout(function () {
            var w = window.innerWidth, h = window.innerHeight;
            if (w === lastSize.w && Math.abs(h - lastSize.h) < 120) return;
            lastSize = { w: w, h: h };
            renderPage();
        }, 250);
    });

    load().then(poll).catch(function () {
        showError(new Error('Tahta yüklenemedi. Sayfayı yenile.'));
        setTimeout(function () { load().then(poll).catch(function () {}); }, 4000);
    });
})();

// Görüntü boyutu: ➖ / ➕ ile 4 kademe (seçim bu cihazda hatırlanır), ⛶ ile tam ekran (Esc ya da tekrar basınca çıkar).
(function () {
    'use strict';
    var layout = document.getElementById('live');
    var wrap = document.getElementById('video-wrap');
    if (!layout || !wrap) return;
    var smaller = document.getElementById('video-smaller');
    var bigger = document.getElementById('video-bigger');
    var maxBtn = document.getElementById('video-max');
    var KEY = 'canliDersGoruntuBoyu';
    var size = 2;
    try { size = Number(localStorage.getItem(KEY)) || 2; } catch (e) { /* gizli sekme */ }

    function apply() {
        size = Math.min(4, Math.max(1, size));
        layout.setAttribute('data-vsize', String(size));
        smaller.disabled = size === 1;
        bigger.disabled = size === 4;
        try { localStorage.setItem(KEY, String(size)); } catch (e) { /* önemli değil */ }
        // Tahta yeni genişliğe göre yeniden çizilsin
        window.dispatchEvent(new Event('resize'));
    }

    function setMax(on) {
        wrap.classList.toggle('max', on);
        document.body.classList.toggle('video-max-open', on);
        maxBtn.querySelector('span').textContent = on ? 'Küçült' : 'Tam ekran';
        maxBtn.title = on ? 'Tam ekrandan çık' : 'Tam ekran';
        smaller.hidden = on;
        bigger.hidden = on;
        if (!on) window.dispatchEvent(new Event('resize'));
    }

    smaller.addEventListener('click', function () { size--; apply(); });
    bigger.addEventListener('click', function () { size++; apply(); });
    maxBtn.addEventListener('click', function () { setMax(!wrap.classList.contains('max')); });
    document.addEventListener('keydown', function (event) {
        if (event.key === 'Escape' && wrap.classList.contains('max')) setMax(false);
    });
    apply();
})();
