(function () {
    const mainEl = document.querySelector('main.detail-main');
    if (!mainEl) return;

    const cardId = mainEl.dataset.cardId || '';
    const cardStableId = mainEl.dataset.cardStableId || '';
    const highResFront = mainEl.dataset.frontImg || '';
    const highResBack = mainEl.dataset.backImg || '';

    function triggerHaptic(ms = 15) {
        if (typeof navigator !== 'undefined' && navigator.vibrate) {
            try { navigator.vibrate(ms); } catch (e) {}
        }
    }

    let isLoupeActive = false;
    const flipContainer = document.querySelector('.flip-container');

    function doCardFlip() {
        triggerHaptic(12);
        if (!flipContainer) return;
        const frontImg = flipContainer.querySelector('.flip-face-front img');
        const backImg = flipContainer.querySelector('.flip-face-back img');
        const getOri = (img) => (img && img.naturalWidth && img.naturalHeight && img.naturalWidth > img.naturalHeight) ? 'landscape' : 'portrait';

        const isFlipped = flipContainer.classList.toggle('is-flipped');
        const frontOri = getOri(frontImg);
        const backOri = getOri(backImg);

        if (isFlipped && backImg && !backImg.naturalWidth) {
            backImg.loading = 'eager';
        }

        const targetOri = isFlipped ? backOri : frontOri;

        if (frontOri !== backOri) {
            setTimeout(() => {
                flipContainer.classList.remove('is-portrait', 'is-landscape');
                flipContainer.classList.add('is-' + targetOri);
            }, 220);
        } else {
            flipContainer.classList.remove('is-portrait', 'is-landscape');
            flipContainer.classList.add('is-' + targetOri);
        }

        const flipBtn = document.getElementById('flipActionBtn');
        if (flipBtn) {
            flipBtn.innerHTML = isFlipped ? '<span class="icon">🔄</span> View Front' : '<span class="icon">🔄</span> View Back';
        }

        if (isLoupeActive) {
            const loupe = document.getElementById('cardLoupe');
            if (loupe) {
                const activeImg = isFlipped ? highResBack : highResFront;
                loupe.style.backgroundImage = "url('" + activeImg + "')";
                const badge = loupe.querySelector('.loupe-badge');
                if (badge) {
                    badge.textContent = isFlipped ? '2X BACK LOUPE' : '2X FRONT LOUPE';
                }
            }
        }
    }

    function toggleCardFlip() {
        if (isLoupeActive) return;
        doCardFlip();
    }

    function showToast(message) {
        const toast = document.getElementById('toastNotification');
        const toastMsg = document.getElementById('toastMessage');
        if (!toast) return;
        if (toastMsg) toastMsg.textContent = message;
        toast.classList.add('toast-show');
        setTimeout(() => {
            toast.classList.remove('toast-show');
        }, 2500);
    }

    const shareBtn = document.getElementById('shareBtn');
    if (shareBtn) {
        shareBtn.addEventListener('click', async () => {
            triggerHaptic(15);
            const h1 = document.querySelector('h1');
            const shareTitle = document.title;
            const shareText = 'Check out this rare Juwan Howard card: ' + (h1 ? h1.textContent : document.title);
            const shareUrl = window.location.href;

            if (navigator.share) {
                try {
                    await navigator.share({ title: shareTitle, text: shareText, url: shareUrl });
                    return;
                } catch (e) {
                    if (e.name === 'AbortError') return;
                }
            }

            try {
                await navigator.clipboard.writeText(shareUrl);
                showToast('🔗 Link copied to clipboard!');
            } catch (err) {
                showToast('Card URL: ' + shareUrl);
            }
        });
    }

    // --- FAVORITES (WATCHLIST) SYNC ---
    const FAVORITES_KEY = 'maulmann_card_favorites';

    function getFavorites() {
        try {
            const data = localStorage.getItem(FAVORITES_KEY);
            return data ? JSON.parse(data) : [];
        } catch (e) {
            return [];
        }
    }

    function getCardIdentifiers() {
        const pathParts = window.location.pathname.split('/');
        const filename = pathParts[pathParts.length - 1];
        const filenameBase = filename.replace('.html', '');
        return [cardStableId, filenameBase];
    }

    function updateDetailFavUI() {
        const favs = getFavorites();
        const ids = getCardIdentifiers();
        const isFav = ids.some(id => favs.includes(id));
        const favBtn = document.getElementById('favBtn');
        const favIcon = document.getElementById('favStarIcon');
        if (!favBtn) return;
        if (isFav) {
            favBtn.classList.add('is-fav');
            if (favIcon) favIcon.textContent = '★';
            favBtn.title = 'Remove from favorites';
        } else {
            favBtn.classList.remove('is-fav');
            if (favIcon) favIcon.textContent = '☆';
            favBtn.title = 'Add to favorites';
        }
    }

    function toggleDetailFav() {
        triggerHaptic(20);
        let favs = getFavorites();
        const ids = getCardIdentifiers();
        const isFav = ids.some(id => favs.includes(id));
        if (isFav) {
            favs = favs.filter(id => !ids.includes(id));
            showToast('Removed from favorites');
        } else {
            ids.forEach(id => {
                if (id && !favs.includes(id)) favs.push(id);
            });
            showToast('⭐ Added to favorites!');
        }
        try {
            localStorage.setItem(FAVORITES_KEY, JSON.stringify(favs));
        } catch (e) {}
        updateDetailFavUI();
        if (typeof navigator !== 'undefined' && navigator.setAppBadge) {
            try {
                if (favs.length > 0) navigator.setAppBadge(favs.length);
                else if (navigator.clearAppBadge) navigator.clearAppBadge();
            } catch (e) {}
        }
    }

    // --- 3D TILT WITH GYROSCOPE ---
    function updateFoilAndTilt(percentX, percentY, rotX, rotY) {
        if (isLoupeActive) return;
        if (flipContainer && !flipContainer.classList.contains('is-flipped')) {
            flipContainer.style.transform = 'perspective(1000px) rotateX(' + rotX + 'deg) rotateY(' + rotY + 'deg) scale3d(1.025, 1.025, 1.025)';
        }
    }

    function resetFoilAndTilt() {
        if (flipContainer) {
            flipContainer.style.transform = '';
        }
    }

    let gyroBound = false;
    function handleDeviceOrientation(e) {
        if (isLoupeActive || e.gamma === null || e.beta === null) return;
        const clampGamma = Math.max(-35, Math.min(35, e.gamma));
        const clampBeta = Math.max(10, Math.min(80, e.beta)) - 45;
        const percentX = ((clampGamma + 35) / 70) * 100;
        const percentY = ((clampBeta + 35) / 70) * 100;
        const rotY = (clampGamma / 35) * 14;
        const rotX = -(clampBeta / 35) * 14;
        updateFoilAndTilt(percentX, percentY, rotX, rotY);
    }

    function initGyroscope() {
        if (gyroBound) return;
        if (typeof DeviceOrientationEvent !== 'undefined' && typeof DeviceOrientationEvent.requestPermission !== 'function') {
            gyroBound = true;
            window.addEventListener('deviceorientation', handleDeviceOrientation, { passive: true });
        }
    }

    if (flipContainer) {
        flipContainer.addEventListener('pointermove', (e) => {
            if (isLoupeActive) return;
            initGyroscope();
            const rect = flipContainer.getBoundingClientRect();
            const x = e.clientX - rect.left;
            const y = e.clientY - rect.top;
            const percentX = (x / rect.width) * 100;
            const percentY = (y / rect.height) * 100;
            const rotX = -((y - rect.height / 2) / (rect.height / 2)) * 12;
            const rotY = ((x - rect.width / 2) / (rect.width / 2)) * 12;
            updateFoilAndTilt(percentX, percentY, rotX, rotY);
        });

        flipContainer.addEventListener('touchmove', (e) => {
            if (isLoupeActive) return;
            initGyroscope();
            const rect = flipContainer.getBoundingClientRect();
            if (e.touches && e.touches.length > 0) {
                const x = e.touches[0].clientX - rect.left;
                const y = e.touches[0].clientY - rect.top;
                const percentX = Math.max(0, Math.min(100, (x / rect.width) * 100));
                const percentY = Math.max(0, Math.min(100, (y / rect.height) * 100));
                const rotX = -((y - rect.height / 2) / (rect.height / 2)) * 12;
                const rotY = ((x - rect.width / 2) / (rect.width / 2)) * 12;
                updateFoilAndTilt(percentX, percentY, rotX, rotY);
            }
        }, { passive: true });

        flipContainer.addEventListener('pointerleave', () => {
            resetFoilAndTilt();
        });

        flipContainer.addEventListener('click', () => {
            initGyroscope();
        }, { passive: true });
    }

    initGyroscope();

    // --- 2K GRADING LOUPE ---
    function toggleLoupeMode() {
        isLoupeActive = !isLoupeActive;
        const loupe = document.getElementById('cardLoupe');
        const loupeBtn = document.getElementById('loupeBtn');
        if (!loupe || !loupeBtn) return;

        if (isLoupeActive) {
            resetFoilAndTilt();
            loupeBtn.classList.add('active-tool');
            loupeBtn.innerHTML = '<span class="icon">✕</span> Exit Loupe';
            if (flipContainer) flipContainer.classList.add('loupe-mode-active');
            const isFlipped = flipContainer && flipContainer.classList.contains('is-flipped');
            const sideName = isFlipped ? 'back' : 'front';
            showToast('🔬 2K Loupe: Drag on ' + sideName + ' scan • Tap Exit Loupe to close');
        } else {
            loupe.style.display = 'none';
            loupeBtn.classList.remove('active-tool');
            loupeBtn.innerHTML = '<span class="icon">🔬</span> 2K Loupe';
            if (flipContainer) flipContainer.classList.remove('loupe-mode-active');
            showToast('Loupe closed');
        }
    }

    function handleLoupeMove(e) {
        if (!isLoupeActive) return;
        if (e.cancelable) {
            e.preventDefault();
        }
        const loupe = document.getElementById('cardLoupe');
        const wrapper = document.querySelector('.card-image-wrapper');
        if (!loupe || !wrapper || !flipContainer) return;

        const isFlipped = flipContainer.classList.contains('is-flipped');
        const activeImgEl = isFlipped
            ? flipContainer.querySelector('.flip-face-back img')
            : flipContainer.querySelector('.flip-face-front img');

        if (!activeImgEl) return;

        const imgRect = activeImgEl.getBoundingClientRect();
        const wrapperRect = wrapper.getBoundingClientRect();

        const clientX = e.touches && e.touches.length > 0 ? e.touches[0].clientX : e.clientX;
        const clientY = e.touches && e.touches.length > 0 ? e.touches[0].clientY : e.clientY;

        const margin = 25;
        if (clientX < imgRect.left - margin || clientX > imgRect.right + margin ||
            clientY < imgRect.top - margin || clientY > imgRect.bottom + margin) {
            loupe.style.display = 'none';
            return;
        }

        loupe.style.display = 'block';
        const x = Math.max(0, Math.min(imgRect.width, clientX - imgRect.left));
        const y = Math.max(0, Math.min(imgRect.height, clientY - imgRect.top));

        const activeImg = isFlipped ? highResBack : highResFront;
        const zoom = 2.0;
        const loupeRadius = 75;

        const badge = loupe.querySelector('.loupe-badge');
        if (badge) {
            badge.textContent = isFlipped ? '2X BACK LOUPE' : '2X FRONT LOUPE';
        }

        loupe.style.left = (clientX - wrapperRect.left) + 'px';
        loupe.style.top = (clientY - wrapperRect.top) + 'px';
        loupe.style.backgroundImage = "url('" + activeImg + "')";
        loupe.style.backgroundSize = (imgRect.width * zoom) + 'px ' + (imgRect.height * zoom) + 'px';
        loupe.style.backgroundPosition = (-(x * zoom - loupeRadius)) + 'px ' + (-(y * zoom - loupeRadius)) + 'px';
    }

    if (flipContainer) {
        flipContainer.addEventListener('mousemove', (e) => {
            if (isLoupeActive) handleLoupeMove(e);
        });
        flipContainer.addEventListener('touchstart', (e) => {
            if (isLoupeActive) {
                if (e.cancelable) e.preventDefault();
                handleLoupeMove(e);
            }
        }, { passive: false });
        flipContainer.addEventListener('touchmove', (e) => {
            if (isLoupeActive) {
                if (e.cancelable) e.preventDefault();
                handleLoupeMove(e);
            }
        }, { passive: false });
        flipContainer.addEventListener('mouseleave', () => {
            if (isLoupeActive) {
                const loupe = document.getElementById('cardLoupe');
                if (loupe) loupe.style.display = 'none';
            }
        });
        flipContainer.addEventListener('touchend', () => {
            if (isLoupeActive) {
                const loupe = document.getElementById('cardLoupe');
                if (loupe) loupe.style.display = 'none';
            }
        });
    }

    document.addEventListener('keydown', function (event) {
        if (event.target && ['INPUT', 'TEXTAREA', 'SELECT'].includes(event.target.tagName)) return;
        if (event.key === 'Escape') {
            if (isLoupeActive) toggleLoupeMode();
        }
        if (event.key === 'ArrowLeft') {
            const prevLink = document.getElementById('prevCardLink');
            if (prevLink) window.location.href = prevLink.href;
        }
        if (event.key === 'ArrowRight') {
            const nextLink = document.getElementById('nextCardLink');
            if (nextLink) window.location.href = nextLink.href;
        }
        if (event.key === 'f' || event.key === 'F') {
            toggleCardFlip();
        }
    });

    // --- ORIENTATION SYNC, BACK LINK ANCHOR & PAGE SWIPE ---
    function initPageChrome() {
        updateDetailFavUI();

        const pathParts = window.location.pathname.split('/');
        const filename = pathParts[pathParts.length - 1];
        if (filename && filename.endsWith('.html')) {
            const slug = filename.replace('.html', '');
            const backLink = document.getElementById('backToOverview');
            if (backLink && !backLink.href.includes('#')) {
                backLink.href += '#' + slug;
            }
        }

        if (flipContainer) {
            const frontImg = flipContainer.querySelector('.flip-face-front img');
            const backImg = flipContainer.querySelector('.flip-face-back img');
            const getOri = (img) => (img && img.naturalWidth && img.naturalHeight && img.naturalWidth > img.naturalHeight) ? 'landscape' : 'portrait';

            const updateFrontOrientation = () => {
                if (frontImg && frontImg.naturalWidth && !flipContainer.classList.contains('is-flipped')) {
                    flipContainer.classList.remove('is-portrait', 'is-landscape');
                    flipContainer.classList.add('is-' + getOri(frontImg));
                }
            };
            const updateBackOrientation = () => {
                if (backImg && backImg.naturalWidth && flipContainer.classList.contains('is-flipped')) {
                    flipContainer.classList.remove('is-portrait', 'is-landscape');
                    flipContainer.classList.add('is-' + getOri(backImg));
                }
            };

            if (frontImg) {
                if (frontImg.complete && frontImg.naturalWidth) updateFrontOrientation();
                else frontImg.addEventListener('load', updateFrontOrientation, { once: true });
            }
            if (backImg) {
                if (backImg.complete && backImg.naturalWidth) updateBackOrientation();
                else backImg.addEventListener('load', updateBackOrientation, { once: true });
            }
        }

        let touchStartX = 0;
        let touchStartY = 0;
        document.addEventListener('touchstart', (e) => {
            if (isLoupeActive) return;
            if (e.target.closest('.card-images-container') || e.target.closest('button') || e.target.closest('a') || e.target.closest('#cardLoupe')) return;
            if (e.touches.length > 0) {
                touchStartX = e.touches[0].clientX;
                touchStartY = e.touches[0].clientY;
            }
        }, { passive: true });

        document.addEventListener('touchend', (e) => {
            if (isLoupeActive) return;
            if (e.target.closest('.card-images-container') || e.target.closest('button') || e.target.closest('a') || e.target.closest('#cardLoupe')) return;
            if (e.changedTouches.length > 0) {
                const diffX = e.changedTouches[0].clientX - touchStartX;
                const diffY = e.changedTouches[0].clientY - touchStartY;
                if (Math.abs(diffX) > 70 && Math.abs(diffX) > Math.abs(diffY) * 1.5) {
                    if (diffX > 0) {
                        const prevLink = document.getElementById('prevCardLink');
                        if (prevLink) window.location.href = prevLink.href;
                    } else {
                        const nextLink = document.getElementById('nextCardLink');
                        if (nextLink) window.location.href = nextLink.href;
                    }
                }
            }
        }, { passive: true });
    }

    // --- LAZY FIRESTORE VOTING & RATING ---
    function getStorage(key) {
        try { return localStorage.getItem(key); } catch (e) { return null; }
    }

    function setStorage(key, val) {
        try { localStorage.setItem(key, val); } catch (e) {}
    }

    const firebaseConfig = {
        apiKey: "AIzaSyCtPPb0fIt3kaKBwDvvBFpVUkyt8-nR2NE",
        authDomain: "maulmann-3f90d.firebaseapp.com",
        projectId: "maulmann-3f90d",
        storageBucket: "maulmann-3f90d.firebasestorage.app",
        messagingSenderId: "252806218272",
        appId: "1:252806218272:web:c38637e537dc958f3eb245",
        measurementId: "G-78BKZH6R67"
    };

    let firebaseLoaderPromise = null;
    let snapshotStarted = false;

    async function ensureFirebase() {
        if (!firebaseLoaderPromise) {
            firebaseLoaderPromise = (async () => {
                const [appMod, fsMod] = await Promise.all([
                    import("https://www.gstatic.com/firebasejs/10.7.1/firebase-app.js"),
                    import("https://www.gstatic.com/firebasejs/10.7.1/firebase-firestore.js")
                ]);
                const app = appMod.getApps().length ? appMod.getApp() : appMod.initializeApp(firebaseConfig);
                const db = fsMod.getFirestore(app);
                return { db, fsMod };
            })().catch((e) => {
                console.warn('Could not initialize Firestore:', e);
                firebaseLoaderPromise = null;
                return null;
            });
        }
        return firebaseLoaderPromise;
    }

    function initVoting() {
        const likeBtn = document.getElementById('like-btn');
        const dislikeBtn = document.getElementById('dislike-btn');
        const likeCountSpan = document.getElementById('like-count');
        const dislikeCountSpan = document.getElementById('dislike-count');

        const averageRatingSpan = document.getElementById('average-rating');
        const ratingCountSpan = document.getElementById('rating-count');
        const starsInner = document.getElementById('stars-inner-width');
        const starInputs = document.querySelectorAll('.star-rating input');
        const starLabels = document.querySelectorAll('.star-rating label');
        const ratingLabel = document.getElementById('rating-value-label');
        const ratingConfirmation = document.getElementById('rating-confirmation');
        const selectedRatingText = document.getElementById('selected-rating-text');
        const selectedRatingDesc = document.getElementById('selected-rating-desc');
        const submitRatingBtn = document.getElementById('submit-rating-btn');
        const cancelRatingBtn = document.getElementById('cancel-rating-btn');
        const voteSection = document.querySelector('.vote-section');

        const localStorageKey = 'voted_' + cardId;
        const localStorageRatingKey = 'voted_rating_' + cardId;

        let pendingRating = null;
        let pendingVoteType = null;

        function disableStarInteraction() {
            starInputs.forEach(input => input.disabled = true);
            if (ratingLabel) {
                ratingLabel.textContent = 'Thank you for rating!';
                ratingLabel.style.color = '#3a7504';
            }
        }

        if (likeBtn && dislikeBtn && getStorage(localStorageKey)) {
            likeBtn.disabled = true;
            dislikeBtn.disabled = true;
            likeBtn.title = 'You have already voted on this card';
            dislikeBtn.title = 'You have already voted on this card';
        }

        if (getStorage(localStorageRatingKey)) {
            disableStarInteraction();
        }

        async function subscribeLiveRatings() {
            if (snapshotStarted || !cardId) return;
            const ctx = await ensureFirebase();
            if (!ctx || snapshotStarted) return;
            snapshotStarted = true;
            try {
                const cardRef = ctx.fsMod.doc(ctx.db, 'Trading_cards', cardId);
                ctx.fsMod.onSnapshot(cardRef, (docSnap) => {
                    if (docSnap && docSnap.exists()) {
                        const data = docSnap.data();
                        if (likeCountSpan) likeCountSpan.textContent = data.likes || 0;
                        if (dislikeCountSpan) dislikeCountSpan.textContent = data.dislikes || 0;

                        const sum = data.ratingSum || 0;
                        const count = data.ratingCount || 0;
                        const average = count > 0 ? (sum / count).toFixed(1) : '0.0';

                        if (averageRatingSpan) averageRatingSpan.textContent = average;
                        if (ratingCountSpan) ratingCountSpan.textContent = count;
                        if (starsInner) {
                            const visualPercentage = (parseFloat(average) / 5) * 100;
                            starsInner.style.width = visualPercentage + '%';
                        }
                    }
                }, () => {});
            } catch (e) {}
        }

        function checkConsent() {
            if (getStorage('user_consent') !== 'accepted') {
                if (window.showConsentBanner) {
                    window.showConsentBanner();
                }
                const warningEl = document.getElementById('consent-needed-warning');
                if (warningEl) {
                    warningEl.style.display = 'block';
                    warningEl.scrollIntoView({ behavior: 'smooth', block: 'center' });
                }
                return false;
            }
            return true;
        }

        async function handleVote(type) {
            if (!cardId || getStorage(localStorageKey)) return;
            pendingVoteType = type;
            if (!checkConsent()) return;

            const ctx = await ensureFirebase();
            if (!ctx) return;
            try {
                subscribeLiveRatings();
                const cardRef = ctx.fsMod.doc(ctx.db, 'Trading_cards', cardId);
                const inc = ctx.fsMod.increment;
                await ctx.fsMod.setDoc(cardRef, {
                    likes: type === 'likes' ? inc(1) : inc(0),
                    dislikes: type === 'dislikes' ? inc(1) : inc(0),
                    ratingCount: inc(0),
                    ratingSum: inc(0)
                }, { merge: true });

                setStorage(localStorageKey, 'true');
                pendingVoteType = null;
                if (likeBtn && dislikeBtn) {
                    likeBtn.disabled = true;
                    dislikeBtn.disabled = true;
                    likeBtn.title = 'You have already voted on this card';
                    dislikeBtn.title = 'You have already voted on this card';
                }
            } catch (error) {
                alert('Could not submit your vote. Please check your network connection or ad-blocker settings.');
            }
        }

        async function submitRating() {
            if (!cardId || !pendingRating || getStorage(localStorageRatingKey)) return;
            if (!checkConsent()) return;

            const ctx = await ensureFirebase();
            if (!ctx) return;
            try {
                subscribeLiveRatings();
                const cardRef = ctx.fsMod.doc(ctx.db, 'Trading_cards', cardId);
                const inc = ctx.fsMod.increment;
                await ctx.fsMod.setDoc(cardRef, {
                    likes: inc(0),
                    dislikes: inc(0),
                    ratingCount: inc(1),
                    ratingSum: inc(parseFloat(pendingRating))
                }, { merge: true });

                setStorage(localStorageRatingKey, 'true');
                disableStarInteraction();
                if (ratingConfirmation) ratingConfirmation.style.display = 'none';
                pendingRating = null;
            } catch (error) {
                alert('Could not submit your rating. Please check your network connection or ad-blocker settings.');
            }
        }

        window.addEventListener('consent-given', () => {
            const warningEl = document.getElementById('consent-needed-warning');
            if (warningEl) warningEl.style.display = 'none';

            subscribeLiveRatings();
            if (pendingRating) {
                submitRating();
            } else if (pendingVoteType) {
                handleVote(pendingVoteType);
                pendingVoteType = null;
            }
        });

        if (likeBtn) likeBtn.addEventListener('click', () => handleVote('likes'));
        if (dislikeBtn) dislikeBtn.addEventListener('click', () => handleVote('dislikes'));

        const ratingDescMap = {
            '5': 'Exceptional - Highest Rating',
            '4.5': 'Very Good',
            '4': 'Good',
            '3.5': 'Nice',
            '3': 'Average',
            '2.5': 'Ok',
            '2': 'Acceptable',
            '1.5': 'Not Good',
            '1': 'Poor',
            '0.5': 'Very Poor - LOWEST RATING'
        };

        starLabels.forEach(label => {
            label.addEventListener('mouseenter', (e) => {
                if (!getStorage(localStorageRatingKey) && ratingLabel) {
                    ratingLabel.textContent = e.target.title;
                }
            });
        });

        const interactiveStars = document.getElementById('interactive-stars');
        if (interactiveStars) {
            interactiveStars.addEventListener('mouseleave', () => {
                if (!getStorage(localStorageRatingKey) && ratingLabel) {
                    ratingLabel.textContent = 'Hover stars (0.5 = Lowest, 5.0 = Highest)';
                }
            });
        }

        starInputs.forEach(input => {
            input.addEventListener('change', (e) => {
                if (getStorage(localStorageRatingKey)) return;
                pendingRating = e.target.value;
                if (selectedRatingText) selectedRatingText.textContent = pendingRating;
                if (selectedRatingDesc) selectedRatingDesc.textContent = ratingDescMap[pendingRating] || '';
                if (ratingLabel) ratingLabel.textContent = e.target.title;
                if (ratingConfirmation) {
                    ratingConfirmation.style.display = 'block';
                    ratingConfirmation.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
                }
            });
        });

        if (submitRatingBtn) submitRatingBtn.addEventListener('click', submitRating);
        if (cancelRatingBtn) {
            cancelRatingBtn.addEventListener('click', () => {
                if (ratingConfirmation) ratingConfirmation.style.display = 'none';
                pendingRating = null;
                starInputs.forEach(input => input.checked = false);
                if (ratingLabel) ratingLabel.textContent = 'Hover stars (0.5 = Lowest, 5.0 = Highest)';
            });
        }

        if (voteSection && getStorage('user_consent') === 'accepted') {
            if ('IntersectionObserver' in window) {
                const observer = new IntersectionObserver((entries) => {
                    if (entries.some(entry => entry.isIntersecting)) {
                        observer.disconnect();
                        subscribeLiveRatings();
                    }
                }, { rootMargin: '300px' });
                observer.observe(voteSection);
            } else {
                subscribeLiveRatings();
            }
        }
    }

    window.toggleCardFlip = toggleCardFlip;
    window.doCardFlip = doCardFlip;
    window.toggleLoupeMode = toggleLoupeMode;
    window.toggleDetailFav = toggleDetailFav;

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', () => {
            initPageChrome();
            initVoting();
        });
    } else {
        initPageChrome();
        initVoting();
    }
})();
