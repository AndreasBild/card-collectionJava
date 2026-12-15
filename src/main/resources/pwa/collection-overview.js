(function () {
    let overviewFilterDebounceTimer = null;
    let indexedWrappers = null;
    let totalIndexedCards = 0;

    function extractPR(cell) {
        if (!cell) return NaN;
        const text = cell.textContent.trim();
        if (!text || text === '-' || text === '—' || text === '') return NaN;
        if (text.includes('/')) {
            const parts = text.split('/');
            return parseInt(parts[1].replace(/\D/g, ''), 10);
        }
        return parseInt(text.replace(/\D/g, ''), 10);
    }

    function ensureRowIndex() {
        if (indexedWrappers) return;
        indexedWrappers = [];
        totalIndexedCards = 0;

        document.querySelectorAll('.season-table-wrapper').forEach(wrapper => {
            const season = wrapper.getAttribute('data-season') || '';
            const counter = wrapper.querySelector('.visible-counter');
            const indexedRows = [];

            const rows = wrapper.querySelectorAll('tr');
            for (let i = 0; i < rows.length; i++) {
                const row = rows[i];
                if (row.querySelector('th')) continue;
                totalIndexedCards++;

                const rookieCell = row.querySelector('td[data-label="Rookie"]');
                const isRookie = rookieCell ? (rookieCell.textContent.trim().toLowerCase() === 'yes') : false;

                const autoCell = row.querySelector('td[data-label="Autograph"]');
                const isAuto = autoCell ? (autoCell.textContent.trim().toLowerCase() === 'yes') : false;

                const patchCell = row.querySelector('td[data-label="Patch"], td[data-label="Game Used"]');
                const isPatch = patchCell ? (patchCell.textContent.trim().toLowerCase() === 'yes') : false;

                const prCell = row.querySelector('td[data-label="Print Run"]');
                const serialCell = row.querySelector('td[data-label="Serial #"], td[data-label="Serial"]');
                const gradeCell = row.querySelector('td[data-label="Grade"]');

                let cardPrintRun = extractPR(prCell);
                if (isNaN(cardPrintRun)) cardPrintRun = extractPR(serialCell);
                const is1of1 = (cardPrintRun === 1);

                const gradeText = gradeCell ? gradeCell.textContent.trim().toLowerCase() : '';
                const isGraded = gradeText !== '' && gradeText !== 'no' && gradeText !== '—' && gradeText !== '-';
                const gradeNum = parseFloat(gradeText);
                const isGemMint = isGraded && (!isNaN(gradeNum) ? (gradeNum >= 9.5) : (gradeText.includes('10') || gradeText.includes('9.5') || gradeText.includes('gem')));

                const link = row.querySelector('a.table-button');
                const filenameBase = row.id || (link ? link.getAttribute('href').split('/').pop().replace('.html', '') : '');
                const stableId = row.getAttribute('data-card-id') || (filenameBase.includes('-') ? filenameBase.substring(filenameBase.lastIndexOf('-') + 1) : filenameBase);

                indexedRows.push({
                    row,
                    text: row.textContent.toLowerCase(),
                    isRookie,
                    isAuto,
                    isPatch,
                    printRun: cardPrintRun,
                    is1of1,
                    isGraded,
                    isGemMint,
                    filenameBase,
                    stableId
                });
            }

            indexedWrappers.push({ wrapper, season, counter, rows: indexedRows });
        });
    }

    function scrollToSeason(seasonId, updateFilter = true) {
        if (!seasonId) return;
        const filterSelect = document.getElementById('seasonFilter');

        if (updateFilter && filterSelect) {
            if (filterSelect.value !== 'all' && filterSelect.value !== seasonId) {
                const options = Array.from(filterSelect.options);
                const match = options.find(o => o.value === seasonId);
                filterSelect.value = match ? seasonId : 'all';
                applyFilters();
            }
        }

        document.querySelectorAll('.season-jump-pill').forEach(pill => {
            const href = pill.getAttribute('href');
            pill.classList.toggle('active', href === '#' + seasonId);
        });

        const targetEl = document.getElementById(seasonId);
        if (targetEl && targetEl.style.display !== 'none') {
            setTimeout(() => {
                targetEl.scrollIntoView({ behavior: 'smooth', block: 'start' });
            }, 50);
        }
    }

    function applyFilters() {
        ensureRowIndex();

        const seasonFilterEl = document.getElementById('seasonFilter');
        const textSearchEl = document.getElementById('textSearch');
        if (!seasonFilterEl || !textSearchEl) return;

        const seasonVal = seasonFilterEl.value;
        const searchValRaw = textSearchEl.value.trim();
        const searchVal = searchValRaw.toLowerCase();

        const prRegex = /^(?:printrun\s*|#\/?\s*)?([<>=]+|\/)?\s*(\d+)$/;
        const prMatch = searchVal.match(prRegex);

        let prOperator = null;
        let prTarget = null;
        if (prMatch) {
            prOperator = prMatch[1] || '<=';
            if (prOperator === '/') prOperator = '<=';
            prTarget = parseInt(prMatch[2], 10);
        }

        const isFavoritesFilter = (searchVal === 'favorites' || searchVal === 'favorite' || searchVal === 'fav');
        const favs = isFavoritesFilter ? getFavorites() : null;
        const terms = (searchVal !== '' && !prMatch && !isFavoritesFilter)
            ? searchVal.split(/\s+/).filter(t => t.length > 0)
            : [];

        let totalVisible = 0;

        for (let w = 0; w < indexedWrappers.length; w++) {
            const item = indexedWrappers[w];
            const seasonMatches = (seasonVal === 'all' || item.season === seasonVal);
            let visibleRowsInSeason = 0;

            if (!seasonMatches) {
                for (let i = 0; i < item.rows.length; i++) {
                    const entry = item.rows[i];
                    if (entry.row.style.display !== 'none') {
                        entry.row.style.display = 'none';
                    }
                    if (typeof clearElementHighlights === 'function') {
                        clearElementHighlights(entry.row);
                    }
                }
            } else {
                for (let i = 0; i < item.rows.length; i++) {
                    const entry = item.rows[i];
                    let isMatch = false;

                    if (isFavoritesFilter) {
                        isMatch = favs.includes(entry.filenameBase) || favs.includes(entry.stableId);
                    } else if (prMatch) {
                        const pr = entry.printRun;
                        if (!isNaN(pr) && pr > 0) {
                            if (prOperator === '<' && pr < prTarget) isMatch = true;
                            else if (prOperator === '<=' && pr <= prTarget) isMatch = true;
                            else if (prOperator === '>' && pr > prTarget) isMatch = true;
                            else if (prOperator === '>=' && pr >= prTarget) isMatch = true;
                            else if ((prOperator === '=' || prOperator === '==') && pr === prTarget) isMatch = true;
                        }
                    } else if (searchVal === '') {
                        isMatch = true;
                    } else if (searchVal === 'gem mint' || searchVal === 'gem-mint' || searchVal === 'gem' || searchVal === 'mint') {
                        isMatch = entry.isGemMint;
                    } else if (searchVal === 'game used' || searchVal === 'game-used') {
                        isMatch = entry.isPatch;
                    } else {
                        isMatch = terms.every(term => {
                            if (term === '1/1' || term === '=1' || term === 'masterpiece' || term === 'masterpieces') {
                                return entry.is1of1;
                            } else if (term === 'pmg') {
                                return entry.text.includes('pmg') || entry.text.includes('precious metal gems');
                            } else if (term === 'auto' || term === 'autograph' || term === 'autographs') {
                                return entry.isAuto;
                            } else if (term === 'patch' || term === 'jersey' || term === 'mem' || term === 'game' || term === 'used' || term === 'game-used') {
                                return entry.isPatch;
                            } else if (term === 'rc' || term === 'rookie' || term === 'rookies') {
                                return entry.isRookie;
                            } else if (term === 'gem' || term === 'mint' || term === 'gemmint') {
                                return entry.isGemMint;
                            } else if (term === 'graded' || term === 'grading' || term === 'slab') {
                                return entry.isGraded;
                            }
                            return entry.text.includes(term);
                        });
                    }

                    if (isMatch) {
                        if (entry.row.style.display !== '') entry.row.style.display = '';
                        visibleRowsInSeason++;
                        totalVisible++;
                        if (terms.length > 0 && typeof highlightElementMatches === 'function') {
                            highlightElementMatches(entry.row, terms);
                        } else if (typeof clearElementHighlights === 'function') {
                            clearElementHighlights(entry.row);
                        }
                    } else {
                        if (entry.row.style.display !== 'none') entry.row.style.display = 'none';
                        if (typeof clearElementHighlights === 'function') {
                            clearElementHighlights(entry.row);
                        }
                    }
                }
            }

            item.wrapper.style.display = (visibleRowsInSeason > 0) ? '' : 'none';
            if (item.counter) {
                item.counter.textContent = visibleRowsInSeason;
                item.counter.style.color = (searchVal !== '') ? '#d4af37' : '#555';
            }
        }

        const filterResultBar = document.getElementById('filterResultBar');
        const filterCountBadge = document.getElementById('filterCountBadge');
        const searchEmptyState = document.getElementById('searchEmptyState');
        const jumpBar = document.querySelector('.season-jump-bar');

        const isFiltered = (seasonVal !== 'all' || searchVal !== '');
        if (isFiltered) {
            if (filterResultBar) filterResultBar.style.display = 'flex';
            if (filterCountBadge) {
                const pct = totalIndexedCards > 0 ? ((totalVisible / totalIndexedCards) * 100).toFixed(1) : '0';
                filterCountBadge.textContent = 'Showing ' + totalVisible.toLocaleString() + ' of ' + totalIndexedCards.toLocaleString() + ' cards (' + pct + '%)';
            }
        } else {
            if (filterResultBar) filterResultBar.style.display = 'none';
        }

        document.querySelectorAll('.filter-chip').forEach(chip => {
            const f = chip.getAttribute('data-filter');
            let q = '';
            if (f === 'favorites') q = 'favorites';
            else if (f === 'masterpiece') q = '= 1';
            else if (f === 'pmg') q = 'pmg';
            else if (f === 'rookie') q = 'rookie';
            else if (f === 'auto') q = 'auto';
            else if (f === 'gameused') q = 'game-used';
            else if (f === 'gemmint') q = 'gem mint';
            else if (f === 'ruby') q = 'ruby';

            const active = searchVal !== '' && (
                searchVal === q ||
                (q === '= 1' && (searchVal === '=1' || searchVal === '1/1' || searchVal === 'masterpiece')) ||
                (q === 'game-used' && (searchVal === 'game used' || searchVal === 'patch' || searchVal === 'jersey'))
            );
            chip.classList.toggle('active', active);
        });

        if (totalVisible === 0) {
            if (searchEmptyState) searchEmptyState.style.display = 'block';
            if (jumpBar) jumpBar.style.display = 'none';
        } else {
            if (searchEmptyState) searchEmptyState.style.display = 'none';
            if (jumpBar) jumpBar.style.display = '';
        }
    }

    function filterByEra(eraKey) {
        ensureRowIndex();

        const eraButtons = document.querySelectorAll('.era-chip');
        const clickedBtn = document.querySelector('.era-chip[data-era="' + eraKey + '"]');
        const isAlreadyActive = clickedBtn && clickedBtn.classList.contains('active');

        eraButtons.forEach(b => b.classList.remove('active'));

        if (isAlreadyActive) {
            clearFilters();
            return;
        }

        if (clickedBtn) clickedBtn.classList.add('active');

        const eraSeasonMap = {
            'bullets': ['1994-95', '1995-96', '1996-97'],
            'wizards': ['1997-98', '1998-99', '1999-00', '2000-01'],
            'mavs_rockets': ['2001-02', '2002-03', '2003-04', '2004-05', '2005-06', '2006-07', '2007-08', '2008-09'],
            'heat': ['2010-11', '2011-12', '2012-13'],
            'panini': ['2012-13', '2013-14', '2014-15', '2015-16', '2016-17', '2017-18', '2018-19', '2019-20', '2020-21', '2021-22', '2022-23', '2023-24', '2024-25']
        };

        const targetSeasons = eraSeasonMap[eraKey] || [];
        let totalVisible = 0;

        for (let w = 0; w < indexedWrappers.length; w++) {
            const item = indexedWrappers[w];
            const isSeasonInEra = targetSeasons.includes(item.season);
            let visibleCount = 0;

            for (let i = 0; i < item.rows.length; i++) {
                const entry = item.rows[i];
                if (isSeasonInEra) {
                    if (entry.row.style.display !== '') entry.row.style.display = '';
                    visibleCount++;
                    totalVisible++;
                } else {
                    if (entry.row.style.display !== 'none') entry.row.style.display = 'none';
                }
            }

            item.wrapper.style.display = isSeasonInEra ? '' : 'none';
            if (item.counter) {
                item.counter.textContent = visibleCount;
                item.counter.style.color = '#d4af37';
            }
        }

        const filterResultBar = document.getElementById('filterResultBar');
        const filterCountBadge = document.getElementById('filterCountBadge');
        if (filterResultBar) filterResultBar.style.display = 'flex';
        if (filterCountBadge) {
            const pct = totalIndexedCards > 0 ? ((totalVisible / totalIndexedCards) * 100).toFixed(1) : '0';
            filterCountBadge.textContent = 'Showing ' + totalVisible.toLocaleString() + ' of ' + totalIndexedCards.toLocaleString() + ' cards (' + pct + '%)';
        }

        const firstMatched = indexedWrappers.find(item => item.wrapper.style.display !== 'none');
        if (firstMatched) {
            firstMatched.wrapper.scrollIntoView({ behavior: 'smooth', block: 'start' });
        }
    }

    const FAVORITES_KEY = 'maulmann_card_favorites';
    function getFavorites() {
        try {
            const data = localStorage.getItem(FAVORITES_KEY);
            return data ? JSON.parse(data) : [];
        } catch (e) {
            return [];
        }
    }

    function updateFavoritesCount() {
        const favs = getFavorites();
        const countEl = document.getElementById('favCount');
        if (countEl) countEl.textContent = favs.length;
    }

    window.exportCollectionCSV = function () {
        const visibleRows = [];
        const headers = [
            'Player', 'Team', 'Season', 'Company', 'Brand',
            'Set / Theme', 'Variant', 'Card #', 'Serial #',
            'Print Run', 'Rookie', 'Game Used', 'Autograph', 'Grade', 'URL'
        ];

        document.querySelectorAll('.season-table-wrapper table tbody tr').forEach(row => {
            if (row.style.display !== 'none') {
                const cells = row.querySelectorAll('td');
                if (cells.length >= 14) {
                    const link = cells[0].querySelector('a');
                    const fullUrl = link ? link.href : '';
                    const cleanText = (el) => {
                        if (!el) return '';
                        const clone = el.cloneNode(true);
                        const favBtn = clone.querySelector('.card-fav-btn');
                        if (favBtn) favBtn.remove();
                        return clone.textContent.trim().replace(/"/g, '""');
                    };

                    visibleRows.push([
                        cleanText(cells[0]),
                        cleanText(cells[1]),
                        cleanText(cells[3]),
                        cleanText(cells[4]),
                        cleanText(cells[5]),
                        cleanText(cells[6]),
                        cleanText(cells[7]),
                        cleanText(cells[8]),
                        cleanText(cells[9]),
                        cleanText(cells[10]),
                        cleanText(cells[11]),
                        cleanText(cells[12]),
                        cleanText(cells[13]),
                        cleanText(cells[14] || cells[13]),
                        fullUrl
                    ]);
                }
            }
        });

        if (visibleRows.length === 0) {
            alert('No visible cards found to export.');
            return;
        }

        let csvContent = '\uFEFF';
        csvContent += headers.map(h => '"' + h + '"').join(',') + '\r\n';
        visibleRows.forEach(row => {
            csvContent += row.map(val => '"' + val + '"').join(',') + '\r\n';
        });

        const blob = new Blob([csvContent], { type: 'text/csv;charset=utf-8;' });
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.setAttribute('href', url);
        const timestamp = new Date().toISOString().slice(0, 10);
        link.setAttribute('download', 'Juwan-Howard-Collection-' + timestamp + '.csv');
        document.body.appendChild(link);
        link.click();
        document.body.removeChild(link);
        URL.revokeObjectURL(url);
    };

    window.toggleQuickFilter = function (filterType) {
        const textSearch = document.getElementById('textSearch');
        const seasonFilter = document.getElementById('seasonFilter');
        if (!textSearch) return;

        let targetQuery = '';
        if (filterType === 'favorites') targetQuery = 'favorites';
        else if (filterType === 'masterpiece') targetQuery = '= 1';
        else if (filterType === 'pmg') targetQuery = 'PMG';
        else if (filterType === 'rookie') targetQuery = 'Rookie';
        else if (filterType === 'auto') targetQuery = 'Auto';
        else if (filterType === 'gameused') targetQuery = 'Game-Used';
        else if (filterType === 'gemmint') targetQuery = 'Gem Mint';
        else if (filterType === 'ruby') targetQuery = 'Ruby';

        const currentVal = textSearch.value.trim().toLowerCase();
        const isAlreadyActive = (currentVal === targetQuery.toLowerCase()) ||
            (filterType === 'masterpiece' && (currentVal === '=1' || currentVal === '1/1' || currentVal === 'masterpiece'));

        if (isAlreadyActive) {
            textSearch.value = '';
        } else {
            if (seasonFilter) seasonFilter.value = 'all';
            textSearch.value = targetQuery;
        }
        applyFilters();
    };

    function clearFilters() {
        const s = document.getElementById('seasonFilter');
        const t = document.getElementById('textSearch');
        if (s) s.value = 'all';
        if (t) t.value = '';
        document.querySelectorAll('.era-chip').forEach(b => b.classList.remove('active'));
        applyFilters();
    }

    window.clearFilters = clearFilters;
    window.filterByEra = filterByEra;
    window.filterByMetric = function (query) {
        const textSearch = document.getElementById('textSearch');
        const seasonFilter = document.getElementById('seasonFilter');
        if (seasonFilter) seasonFilter.value = 'all';
        if (textSearch) {
            textSearch.value = query;
            applyFilters();
            const filterSection = document.querySelector('.collection-controls');
            if (filterSection) {
                filterSection.scrollIntoView({ behavior: 'smooth', block: 'start' });
            }
        }
    };

    function initOverviewPage() {
        updateFavoritesCount();

        const seasonSelect = document.getElementById('seasonFilter');
        if (seasonSelect) {
            seasonSelect.addEventListener('change', () => {
                applyFilters();
                const seasonVal = seasonSelect.value;
                if (seasonVal !== 'all') {
                    scrollToSeason(seasonVal, false);
                }
            });
        }

        const overviewSearchInput = document.getElementById('textSearch');
        if (overviewSearchInput) {
            overviewSearchInput.addEventListener('input', () => {
                clearTimeout(overviewFilterDebounceTimer);
                overviewFilterDebounceTimer = setTimeout(() => {
                    window.requestAnimationFrame(applyFilters);
                }, 100);
            });
        }

        document.addEventListener('keydown', (e) => {
            if (['INPUT', 'TEXTAREA', 'SELECT'].includes(e.target.tagName)) {
                if (e.key === 'Escape') {
                    e.target.blur();
                    clearFilters();
                }
                return;
            }
            if (e.key === '/' || ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k')) {
                e.preventDefault();
                if (overviewSearchInput) {
                    overviewSearchInput.focus();
                    overviewSearchInput.select();
                }
            } else if (e.key === 'Escape') {
                clearFilters();
            }
        });

        const urlParams = new URLSearchParams(window.location.search);
        const queryParam = urlParams.get('q') || urlParams.get('search');
        if (queryParam && overviewSearchInput) {
            overviewSearchInput.value = queryParam;
            applyFilters();
        }

        document.querySelectorAll('.season-jump-pill').forEach(pill => {
            pill.addEventListener('click', (e) => {
                e.preventDefault();
                const href = pill.getAttribute('href');
                if (href && href.startsWith('#')) {
                    const seasonId = href.substring(1);
                    history.pushState(null, '', href);
                    scrollToSeason(seasonId, true);
                }
            });
        });

        window.addEventListener('hashchange', () => {
            const hash = window.location.hash;
            if (hash && hash.length > 1) {
                scrollToSeason(hash.substring(1), true);
            }
        });

        const savedCardId = sessionStorage.getItem('lastClickedCard');
        if (savedCardId) {
            const targetRow = document.getElementById(savedCardId);
            if (targetRow) {
                setTimeout(() => {
                    targetRow.scrollIntoView({ behavior: 'smooth', block: 'center' });
                    targetRow.style.backgroundColor = '#ffffcc';
                    setTimeout(() => {
                        targetRow.style.backgroundColor = '';
                    }, 2000);
                }, 100);
            }
            sessionStorage.removeItem('lastClickedCard');
        } else {
            const hash = window.location.hash;
            if (hash && hash.length > 1) {
                scrollToSeason(hash.substring(1), true);
            }
        }

        document.querySelectorAll('.season-table-wrapper table').forEach(table => {
            const headers = table.querySelectorAll('th');
            headers.forEach((header, index) => {
                header.title = 'Click to sort';
                const icon = document.createElement('span');
                icon.innerHTML = ' &#8693;';
                icon.style.opacity = '0.3';
                icon.style.fontSize = '0.85em';
                icon.style.marginLeft = '6px';
                header.appendChild(icon);

                let sortAsc = true;
                header.addEventListener('click', () => {
                    headers.forEach(h => {
                        const span = h.querySelector('span');
                        if (span) {
                            span.innerHTML = ' &#8693;';
                            span.style.opacity = '0.3';
                        }
                    });

                    icon.innerHTML = sortAsc ? ' &#9650;' : ' &#9660;';
                    icon.style.opacity = '1';

                    const tbody = table.querySelector('tbody') || table;
                    const rowArray = Array.from(table.querySelectorAll('tr'));
                    rowArray.shift();

                    rowArray.sort((a, b) => {
                        const aCell = a.children[index];
                        const bCell = b.children[index];
                        const aText = aCell ? aCell.textContent.trim() : '';
                        const bText = bCell ? bCell.textContent.trim() : '';
                        return aText.localeCompare(bText, undefined, {
                            numeric: true,
                            sensitivity: 'base'
                        }) * (sortAsc ? 1 : -1);
                    });

                    rowArray.forEach(row => tbody.appendChild(row));
                    sortAsc = !sortAsc;
                });
            });

            table.addEventListener('click', (e) => {
                const row = e.target.closest('tr');
                if (row && row.id) {
                    sessionStorage.setItem('lastClickedCard', row.id);
                }
            });
        });
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', initOverviewPage);
    } else {
        initOverviewPage();
    }
})();
