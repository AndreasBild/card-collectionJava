<!DOCTYPE html>
<html lang="en">
<head>
    ${headHtml?no_esc}
    <#if jsonLd??>${jsonLd?no_esc}</#if>
</head>
<body class="binder-body">
{{CONSENT_BANNER}}
${topNavHtml?no_esc}

<main class="binder-main-view">
    <#if breadcrumbHtml??>${breadcrumbHtml?no_esc}</#if>

    <header class="binder-header">
        <span class="binder-badge">📖 Virtual Ultra-PRO Collection</span>
        <h1>3D 9-Pocket Collector's Binder</h1>
        <p class="sub-title">Flip through the complete Juwan Howard card vault in an authentic 9-pocket archival sleeve binder</p>
    </header>

    <!-- BINDER CONTROLS & STATUS BAR -->
    <div class="binder-toolbar">
        <div class="binder-pagination-info">
            <button type="button" class="modern-button binder-nav-btn" id="prevPageBtn" onclick="changeBinderPage(-1)" aria-label="Previous Binder Page">&laquo; Prev Page</button>
            <div class="page-indicator">
                <span>Page <strong id="currentPageNum">1</strong> of <strong id="totalPagesNum">${totalPages!1}</strong></span>
                <span class="page-sub-count">(${totalCards!0} Total Cards)</span>
            </div>
            <button type="button" class="modern-button binder-nav-btn" id="nextPageBtn" onclick="changeBinderPage(1)" aria-label="Next Binder Page">Next Page &raquo;</button>
        </div>

        <div class="binder-quick-jump">
            <label for="pageSelect" class="sr-only">Jump to page:</label>
            <select id="pageSelect" class="binder-select" onchange="jumpToPage(this.value)" aria-label="Jump directly to binder page">
                <#if (totalPages!1) gte 1>
                    <#list 1..(totalPages!1) as pNum>
                        <option value="${pNum}">Page ${pNum}</option>
                    </#list>
                </#if>
            </select>
            <button type="button" class="modern-button binder-tool-btn" onclick="flipAllVisibleCards()" title="Flip all cards on this page to back/front side">&#x1F504; Flip All Cards</button>
        </div>

        <div class="binder-shortcuts-hint" aria-label="Keyboard Navigation Shortcuts">
            <span class="shortcut-pill"><kbd>&larr;</kbd> / <kbd>&rarr;</kbd> Flip Page</span>
            <span class="shortcut-pill"><kbd>F</kbd> Flip Cards</span>
            <span class="shortcut-pill"><kbd>Home</kbd> / <kbd>End</kbd> First/Last</span>
        </div>
    </div>

    <!-- 3D BINDER CONTAINER -->
    <div class="binder-stage">
        <div class="binder-book" id="binderBook">
            <!-- Left Ring Spine -->
            <div class="binder-spine" aria-hidden="true">
                <div class="binder-ring ring-1"></div>
                <div class="binder-ring ring-2"></div>
                <div class="binder-ring ring-3"></div>
            </div>

            <!-- BINDER ACTIVE PAGE CONTAINER (Page 1 SSR; subsequent pages hydrated from binder-data.json) -->
            <div class="binder-pages-wrapper">
                <#if firstPageSlots?? && (firstPageSlots?size > 0)>
                    <div class="binder-sheet active-sheet" id="binderActiveSheet" data-page-index="1">
                        <div class="pocket-grid-9" id="binderPocketGrid">
                            <#list firstPageSlots as slot>
                                <#if slot.isEmpty?? && slot.isEmpty>
                                    <div class="pocket-slot empty-pocket" aria-hidden="true">
                                        <div class="pocket-sleeve-weld"></div>
                                        <div class="empty-slot-watermark">
                                            <span class="empty-icon">🛡️</span>
                                            <span class="empty-text">Empty Sleeve</span>
                                        </div>
                                    </div>
                                <#else>
                                    <div class="pocket-slot">
                                        <div class="pocket-sleeve-weld"></div>
                                        <div class="pocket-sleeve-glare" aria-hidden="true"></div>

                                        <!-- CARD FLIP CONTAINER INSIDE POCKET -->
                                        <div class="pocket-card-flip" onclick="togglePocketCardFlip(this)" title="Tap to flip card • Click icon to open details">
                                            <div class="pocket-card-inner">
                                                <!-- FRONT FACE -->
                                                <div class="pocket-card-front ${slot.frontOrientationClass!'is-portrait'}">
                                                    <#if slot.hasFrontScan!true>
                                                        <picture class="pocket-picture">
                                                            <source type="image/avif" srcset="${slot.frontImg}">
                                                            <img src="${slot.frontImgFallback!slot.frontImg}"
                                                                 width="${slot.frontWidth!286}" height="${slot.frontHeight!400}"
                                                                 alt="${slot.title} - Front"
                                                                 title="${slot.title} - Front"
                                                                 <#if (slot?index < 3)>loading="eager" fetchpriority="high"<#else>loading="lazy"</#if>
                                                                 decoding="async" class="pocket-card-img">
                                                        </picture>
                                                    <#else>
                                                        <div class="pocket-scan-placeholder" role="img" aria-label="${slot.title} - Front">
                                                            <span class="pocket-placeholder-icon" aria-hidden="true">&#x1F3C0;</span>
                                                            <span class="pocket-placeholder-label">Scan Pending</span>
                                                        </div>
                                                    </#if>
                                                    <div class="pocket-card-overlay">
                                                        <#if slot.is1of1!false><span class="pocket-badge b-1of1">1/1</span></#if>
                                                        <#if slot.isAuto!false><span class="pocket-badge b-auto">AUTO</span></#if>
                                                        <#if slot.isPatch!false><span class="pocket-badge b-patch">MEM</span></#if>
                                                        <#if slot.isRookie!false><span class="pocket-badge b-rc">RC</span></#if>
                                                    </div>
                                                </div>
                                                <!-- BACK FACE -->
                                                <div class="pocket-card-back ${slot.backOrientationClass!'is-portrait'}">
                                                    <#if slot.hasBackScan!true>
                                                        <picture class="pocket-picture">
                                                            <source type="image/avif" srcset="${slot.backImg}">
                                                            <img src="${slot.backImgFallback!slot.backImg}"
                                                                 width="${slot.backWidth!286}" height="${slot.backHeight!400}"
                                                                 alt="${slot.title} - Back" title="${slot.title} - Back" loading="lazy" decoding="async" class="pocket-card-img">
                                                        </picture>
                                                    <#else>
                                                        <div class="pocket-scan-placeholder" role="img" aria-label="${slot.title} - Back">
                                                            <span class="pocket-placeholder-icon" aria-hidden="true">&#x1F4DC;</span>
                                                            <span class="pocket-placeholder-label">Scan Pending</span>
                                                        </div>
                                                    </#if>
                                                </div>
                                            </div>
                                        </div>

                                        <!-- ACTION BUTTONS HOVER -->
                                        <div class="pocket-actions">
                                            <a href="${slot.url}" class="pocket-detail-link" title="Open full detail view for ${slot.title}" onclick="event.stopPropagation()">
                                                <span>🔍 Details</span>
                                            </a>
                                        </div>

                                        <div class="pocket-caption">
                                            <span class="caption-title">${slot.season} ${slot.brand}</span>
                                            <span class="caption-var">${slot.variant} <#if slot.serial?? && slot.serial != ''>&bull; ${slot.serial}</#if></span>
                                        </div>
                                    </div>
                                </#if>
                            </#list>
                        </div>
                    </div>
                <#else>
                    <p class="binder-empty-msg">No cards loaded in the binder.</p>
                </#if>
            </div>
        </div>
    </div>

    <!-- KEYBOARD & TOUCH HINT -->
    <p class="binder-help-hint">&#x2190; Use Left/Right Arrow Keys or Swipe to turn binder pages &bull; Tap cards to flip &#x2192;</p>
</main>

${footerHtml?no_esc}

<script>
    let currentBinderPage = 1;
    const totalBinderPages = ${totalPages!1};
    const BINDER_DATA_URL = 'binder-data.json?v=${buildId!"stable"}';
    let binderCardsPromise = null;

    function escapeHtml(str) {
        if (str === null || str === undefined) return '';
        return String(str)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#39;');
    }

    function loadBinderCards() {
        if (!binderCardsPromise) {
            binderCardsPromise = fetch(BINDER_DATA_URL).then(r => {
                if (!r.ok) throw new Error('HTTP ' + r.status);
                return r.json();
            });
        }
        return binderCardsPromise;
    }

    function renderPocketSlot(card) {
        if (!card) {
            return '<div class="pocket-slot empty-pocket" aria-hidden="true">' +
                '<div class="pocket-sleeve-weld"></div>' +
                '<div class="empty-slot-watermark"><span class="empty-icon">🛡️</span><span class="empty-text">Empty Sleeve</span></div>' +
                '</div>';
        }
        const fOri = card.fl ? 'is-landscape' : 'is-portrait';
        const bOri = card.bl ? 'is-landscape' : 'is-portrait';
        const fw = card.fl ? 400 : 286;
        const fh = card.fl ? 286 : 400;
        const bw = card.bl ? 400 : 286;
        const bh = card.bl ? 286 : 400;
        const title = escapeHtml(card.t);
        const frontImg = escapeHtml(card.f);
        const backImg = escapeHtml(card.k);
        const badges =
            (card.o ? '<span class="pocket-badge b-1of1">1/1</span>' : '') +
            (card.a ? '<span class="pocket-badge b-auto">AUTO</span>' : '') +
            (card.p ? '<span class="pocket-badge b-patch">MEM</span>' : '') +
            (card.r ? '<span class="pocket-badge b-rc">RC</span>' : '');
        const serialHtml = card.n ? ' &bull; ' + escapeHtml(card.n) : '';

        const frontMediaHtml = card.f
            ? '<picture class="pocket-picture"><source type="image/avif" srcset="' + frontImg + '">' +
              '<img src="' + frontImg + '" width="' + fw + '" height="' + fh + '" alt="' + title + ' - Front" title="' + title + ' - Front" loading="eager" decoding="async" class="pocket-card-img"></picture>'
            : '<div class="pocket-scan-placeholder" role="img" aria-label="' + title + ' - Front"><span class="pocket-placeholder-icon" aria-hidden="true">&#x1F3C0;</span><span class="pocket-placeholder-label">Scan Pending</span></div>';
        const backMediaHtml = card.k
            ? '<picture class="pocket-picture"><source type="image/avif" srcset="' + backImg + '">' +
              '<img src="' + backImg + '" width="' + bw + '" height="' + bh + '" alt="' + title + ' - Back" title="' + title + ' - Back" loading="lazy" decoding="async" class="pocket-card-img"></picture>'
            : '<div class="pocket-scan-placeholder" role="img" aria-label="' + title + ' - Back"><span class="pocket-placeholder-icon" aria-hidden="true">&#x1F4DC;</span><span class="pocket-placeholder-label">Scan Pending</span></div>';

        return '<div class="pocket-slot">' +
            '<div class="pocket-sleeve-weld"></div>' +
            '<div class="pocket-sleeve-glare" aria-hidden="true"></div>' +
            '<div class="pocket-card-flip" onclick="togglePocketCardFlip(this)" title="Tap to flip card • Click icon to open details">' +
            '<div class="pocket-card-inner">' +
            '<div class="pocket-card-front ' + fOri + '">' +
            frontMediaHtml +
            '<div class="pocket-card-overlay">' + badges + '</div></div>' +
            '<div class="pocket-card-back ' + bOri + '">' +
            backMediaHtml +
            '</div></div></div>' +
            '<div class="pocket-actions"><a href="' + escapeHtml(card.u) + '" class="pocket-detail-link" title="Open full detail view for ' + title + '" onclick="event.stopPropagation()"><span>🔍 Details</span></a></div>' +
            '<div class="pocket-caption"><span class="caption-title">' + escapeHtml(card.s) + ' ' + escapeHtml(card.b) + '</span>' +
            '<span class="caption-var">' + escapeHtml(card.v) + serialHtml + '</span></div></div>';
    }

    function updateBinderControls() {
        const currEl = document.getElementById('currentPageNum');
        if (currEl) currEl.textContent = currentBinderPage;

        const selectEl = document.getElementById('pageSelect');
        if (selectEl) selectEl.value = currentBinderPage;

        const prevBtn = document.getElementById('prevPageBtn');
        const nextBtn = document.getElementById('nextPageBtn');
        if (prevBtn) prevBtn.disabled = (currentBinderPage <= 1);
        if (nextBtn) nextBtn.disabled = (currentBinderPage >= totalBinderPages);
    }

    async function renderBinderPage(pageNum) {
        updateBinderControls();
        const grid = document.getElementById('binderPocketGrid');
        const sheet = document.getElementById('binderActiveSheet');
        if (!grid || !sheet) return;

        try {
            const allCards = await loadBinderCards();
            if (currentBinderPage !== pageNum) return;
            const start = (pageNum - 1) * 9;
            let html = '';
            for (let i = 0; i < 9; i++) {
                html += renderPocketSlot(allCards[start + i]);
            }
            sheet.dataset.pageIndex = pageNum;
            grid.innerHTML = html;

            const stage = document.querySelector('.binder-stage');
            if (stage && window.scrollY > stage.offsetTop + 100) {
                stage.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
            }
        } catch (err) {
            console.error('Failed to load binder page:', err);
        }
    }

    function changeBinderPage(delta) {
        const target = currentBinderPage + delta;
        if (target >= 1 && target <= totalBinderPages) {
            currentBinderPage = target;
            renderBinderPage(target);
        }
    }

    function jumpToPage(val) {
        const p = parseInt(val, 10);
        if (!isNaN(p) && p >= 1 && p <= totalBinderPages) {
            currentBinderPage = p;
            renderBinderPage(p);
        }
    }

    function togglePocketCardFlip(el) {
        el.classList.toggle('flipped');
    }

    function flipAllVisibleCards() {
        const activeSheet = document.querySelector('.binder-sheet.active-sheet');
        if (!activeSheet) return;
        const flips = activeSheet.querySelectorAll('.pocket-card-flip');
        const anyFlipped = Array.from(flips).some(f => f.classList.contains('flipped'));
        flips.forEach(f => {
            if (anyFlipped) {
                f.classList.remove('flipped');
            } else {
                f.classList.add('flipped');
            }
        });
    }

    // Keyboard Arrow Navigation
    document.addEventListener('keydown', (e) => {
        if (['INPUT', 'TEXTAREA', 'SELECT'].includes(e.target.tagName)) return;
        if (e.key === 'ArrowLeft') {
            changeBinderPage(-1);
        } else if (e.key === 'ArrowRight') {
            changeBinderPage(1);
        } else if (e.key === 'f' || e.key === 'F') {
            flipAllVisibleCards();
        } else if (e.key === 'Home') {
            currentBinderPage = 1;
            renderBinderPage(1);
        } else if (e.key === 'End') {
            currentBinderPage = totalBinderPages;
            renderBinderPage(totalBinderPages);
        }
    });

    // Touch Swipe Navigation for Mobile/Tablet
    let touchStartX = 0;
    let touchStartY = 0;

    const book = document.getElementById('binderBook');
    if (book) {
        book.addEventListener('touchstart', (e) => {
            if (e.touches.length > 0) {
                touchStartX = e.touches[0].clientX;
                touchStartY = e.touches[0].clientY;
            }
        }, { passive: true });

        book.addEventListener('touchend', (e) => {
            if (e.changedTouches.length > 0) {
                const diffX = e.changedTouches[0].clientX - touchStartX;
                const diffY = e.changedTouches[0].clientY - touchStartY;
                if (Math.abs(diffX) > 60 && Math.abs(diffX) > Math.abs(diffY) * 1.4) {
                    if (diffX > 0) {
                        changeBinderPage(-1); // Swipe Right -> Prev Page
                    } else {
                        changeBinderPage(1);  // Swipe Left -> Next Page
                    }
                }
            }
        }, { passive: true });
    }

    document.addEventListener('DOMContentLoaded', () => {
        updateBinderControls();
    });
</script>
</body>
</html>
