<!DOCTYPE html>
<html lang="en">
<head>
    ${headHtml?no_esc}
    <#if jsonLd??>${jsonLd?no_esc}</#if>
</head>
<body id="top">
${topNavHtml?no_esc}
<main class="detail-main">
    <#if breadcrumbHtml??>${breadcrumbHtml?no_esc}</#if>
    <header class="detail-header">
        <h1>${pageTitle}</h1>
        <p class="sub-title">${subTitle}</p>
    </header>

    <details class="analytics-accordion context-card full-width" id="analyticsAccordion" open>
        <summary class="analytics-summary-bar">
            <div class="summary-left">
                <span class="summary-title">&#x1F4C8; Vault Analytics</span>
            </div>
            <div class="summary-badges">
                <#if (stats.formattedEstimatedValue)?? && (stats.totalEstimatedValue > 0)>
                    <span class="vault-valuation-badge" title="Estimated Total Collection Market Valuation">&#x1F4B0; <strong>${stats.formattedEstimatedValue}</strong></span>
                </#if>
                <span class="vault-count-badge"><strong>${(stats.totalCards)!"1,000+"}</strong> Cards</span>
                <span class="vault-count-badge gold"><strong>${(stats.count1of1)!0}</strong> 1/1s</span>
            </div>
            <span class="summary-toggle-icon" aria-hidden="true">&#x25BE;</span>
        </summary>
        <div class="metrics-grid">
            <div class="metric-card">
                <h3>&#x1F48E; Rarity Tier Breakdown</h3>
                <div class="meter-group clickable-metric" onclick="filterByMetric('=1')" title="Click to filter 1/1 Masterpieces">
                    <div class="meter-label"><span>1/1 Masterpieces</span> <strong>${(stats.count1of1)!0}</strong></div>
                    <div class="meter-bar-track"><div class="meter-bar" style="width: ${(stats.pct1of1)!0}%;"></div></div>
                </div>
                <div class="meter-group clickable-metric" onclick="filterByMetric('<=10')" title="Click to filter Ultra SP (&le; 10)">
                    <div class="meter-label"><span>Ultra SP (&le; 10)</span> <strong>${(stats.countUltraSp)!0}</strong></div>
                    <div class="meter-bar-track"><div class="meter-bar gold" style="width: ${(stats.pctUltraSp)!0}%;"></div></div>
                </div>
                <div class="meter-group clickable-metric" onclick="filterByMetric('<=100')" title="Click to filter Serialized (&le; 100)">
                    <div class="meter-label"><span>Serialized (&le; 100)</span> <strong>${(stats.countSerialized)!0}</strong></div>
                    <div class="meter-bar-track"><div class="meter-bar blue" style="width: ${(stats.pctSerialized)!0}%;"></div></div>
                </div>
            </div>

            <div class="metric-card">
                <h3>&#x270D;&#xFE0F; Attributes & Special Types</h3>
                <div class="meter-group clickable-metric" onclick="filterByMetric('auto')" title="Click to filter Autographs">
                    <div class="meter-label"><span>Autographs</span> <strong>${(stats.countAutographs)!0}</strong></div>
                    <div class="meter-bar-track"><div class="meter-bar green" style="width: ${(stats.pctAutographs)!0}%;"></div></div>
                </div>
                <div class="meter-group clickable-metric" onclick="filterByMetric('patch')" title="Click to filter Game-Used Patch / Mem">
                    <div class="meter-label"><span>Game-Used Patch / Mem</span> <strong>${(stats.countPatches)!0}</strong></div>
                    <div class="meter-bar-track"><div class="meter-bar purple" style="width: ${(stats.pctPatches)!0}%;"></div></div>
                </div>
                <div class="meter-group clickable-metric" onclick="filterByMetric('rookie')" title="Click to filter Rookie Cards">
                    <div class="meter-label"><span>Rookie Cards (RC)</span> <strong>${(stats.countRookies)!0}</strong></div>
                    <div class="meter-bar-track"><div class="meter-bar orange" style="width: ${(stats.pctRookies)!0}%;"></div></div>
                </div>
            </div>

            <div class="metric-card">
                <h3>&#x1F3C5; Grading Census</h3>
                <div class="meter-group clickable-metric" onclick="filterByMetric('gem mint')" title="Click to filter Gem Mint cards">
                    <div class="meter-label"><span>Gem Mint (PSA 10 / BGS 9.5)</span> <strong>${(stats.countGemMint)!0}</strong></div>
                    <div class="meter-bar-track"><div class="meter-bar emerald" style="width: ${(stats.pctGemMint)!0}%;"></div></div>
                </div>
                <div class="meter-group clickable-metric" onclick="filterByMetric('graded')" title="Click to filter Graded cards">
                    <div class="meter-label"><span>Graded Total (PSA, BGS)</span> <strong>${(stats.countGradedTotal)!0}</strong></div>
                    <div class="meter-bar-track"><div class="meter-bar cyan" style="width: ${(stats.pctGradedTotal)!0}%;"></div></div>
                </div>
            </div>

            <div class="metric-card rainbow-metric-card">
                <h3>&#x1F308; Set & Rainbow Tracker</h3>
                <div class="meter-group clickable-metric" onclick="window.location.href='rainbows.html'" title="Open Parallel Rainbow Tracker">
                    <div class="meter-label"><span>Tracked Parallel Rainbows</span> <strong>Explore &rarr;</strong></div>
                    <div class="meter-bar-track"><div class="meter-bar gold" style="width: 100%;"></div></div>
                </div>
                <div class="meter-group clickable-metric" onclick="window.location.href='binder.html'" title="Open 3D 9-Pocket Binder">
                    <div class="meter-label"><span>3D 9-Pocket Binder View</span> <strong>Open &rarr;</strong></div>
                    <div class="meter-bar-track"><div class="meter-bar cyan" style="width: 100%;"></div></div>
                </div>
            </div>
        </div>
    </details>

    <#if seasons?has_content>
        <div class="view-mode-bar">
            <div class="view-mode-primary">
                <span class="view-label">&#x1F441;&#xFE0F; Views &amp; Tools:</span>
                <button id="viewBinderBtn" class="view-btn" onclick="window.location.href='binder.html'">&#x1F4D2; 3D Binder</button>
                <button id="viewRainbowBtn" class="view-btn" onclick="window.location.href='rainbows.html'">&#x1F308; Rainbows</button>
            </div>
            <div class="view-mode-actions">
                <div class="export-dropdown-wrap">
                    <button id="exportDropdownBtn" type="button" class="export-dropdown-btn" onclick="toggleExportMenu(event)" aria-expanded="false">📥 Export / Tools &#x25BE;</button>
                    <div id="exportMenuDropdown" class="export-dropdown-menu" style="display: none;">
                        <button type="button" class="export-menu-item" onclick="exportCollectionCSV()">📥 Export CSV (Excel)</button>
                        <button type="button" class="export-menu-item" onclick="exportCollectionJSON()">📄 Export JSON</button>
                        <#if (pageTitle!"")?contains("Wantlist")>
                            <button type="button" class="export-menu-item" onclick="printWantlist()">🖨️ Print Checklist</button>
                        </#if>
                    </div>
                </div>
            </div>
        </div>

        <div class="quick-filter-chips" aria-label="Quick Filter Highlights">
            <span class="quick-filter-title">⚡ Highlights:</span>
            <button type="button" class="filter-chip" onclick="toggleQuickFilter('favorites')" data-filter="favorites" id="favFilterChip">⭐ My Favorites (<span id="favCount">0</span>)</button>
            <button type="button" class="filter-chip" onclick="toggleQuickFilter('masterpiece')" data-filter="masterpiece">🔥 1/1 Masterpieces</button>
            <button type="button" class="filter-chip" onclick="toggleQuickFilter('pmg')" data-filter="pmg">💎 PMG</button>
            <button type="button" class="filter-chip" onclick="toggleQuickFilter('rookie')" data-filter="rookie">⭐ Rookies</button>
            <button type="button" class="filter-chip" onclick="toggleQuickFilter('auto')" data-filter="auto">✍️ Autographs</button>
            <button type="button" class="filter-chip" onclick="toggleQuickFilter('gameused')" data-filter="gameused">🛡️ Game-Used</button>
            <button type="button" class="filter-chip" onclick="toggleQuickFilter('gemmint')" data-filter="gemmint">🏅 Gem Mint (9.5+)</button>
            <button type="button" class="filter-chip" onclick="toggleQuickFilter('ruby')" data-filter="ruby">🔴 Star Rubies</button>
        </div>

        <div class="career-era-chips" aria-label="Career Era Filter Navigation">
            <span class="era-chip-title">🏀 Career Eras:</span>
            <button type="button" class="era-chip" onclick="filterByEra('bullets')" data-era="bullets">🏛️ Bullets Era (1994–97)</button>
            <button type="button" class="era-chip" onclick="filterByEra('wizards')" data-era="wizards">🧙 Wizards Era (1997–01)</button>
            <button type="button" class="era-chip" onclick="filterByEra('mavs_rockets')" data-era="mavs_rockets">🚀 Mavs &amp; Rockets (2001–07)</button>
            <button type="button" class="era-chip" onclick="filterByEra('heat')" data-era="heat">🏆 Heat Champions (2010–13)</button>
            <button type="button" class="era-chip" onclick="filterByEra('panini')" data-era="panini">✨ Modern Panini (2014+)</button>
        </div>

        <div class="collection-controls filter-container">
            <label for="seasonFilter" class="filter-label">Filter Collection:</label>
            <select id="seasonFilter" name="seasonFilter" class="filter-select" aria-label="Filter cards by season">
                <option value="all">All Seasons</option>
                <#list seasons as season>
                    <option value="${season.id}">${season.name}</option>
                </#list>
            </select>
            <div class="search-input-wrapper">
                <input type="text" id="textSearch" name="textSearch" class="filter-input" list="hobby-terms"
                       placeholder="Search PMG, Auto or Print Run <25, =1... (Press / to focus)"
                       aria-label="Search cards by keyword, serial number, or print run">
                <span class="search-hotkey-badge" title="Press / or Cmd+K to search"><kbd>Cmd+K</kbd> <kbd>/</kbd></span>
            </div>
            <datalist id="hobby-terms">
                <option value="= 1">
                <option value="<= 10">
                <option value="<= 25">
                <option value="<= 100">
                <option value="Precious Metal Gems">
                <option value="Refractor">
                <option value="Autograph">
                <option value="Legacy Collection">
                <option value="Ruby">
                <option value="Game Used / Patch">
            </datalist>
        </div>

        <div id="filterResultBar" class="filter-result-bar" style="display: none;">
            <span id="filterCountBadge" class="filter-count-badge"></span>
            <button id="clearFiltersBtn" type="button" class="clear-filter-btn" onclick="clearFilters()">✕ Clear Filter</button>
        </div>

        <div id="searchEmptyState" class="search-empty-state" style="display: none;">
            <div class="empty-state-icon">🔍</div>
            <h3>No Cards Match Your Search</h3>
            <p>No cards were found matching your current filter criteria.</p>
            <button type="button" class="modern-button" onclick="clearFilters()">Reset Filters</button>
        </div>

        <nav class="season-jump-bar" aria-label="Season Quick Navigation">
            <span class="season-jump-title">&#9889; Jump:</span>
            <#list seasons as season>
                <a href="#${season.id}" class="season-jump-pill">${season.name}</a>
            </#list>
        </nav>

    <#list seasons as season>
        <div class="season-table-wrapper" id="${season.id}" data-season="${season.id}">
            <div class="season-header">
                <h2 class="season-title">${season.name}</h2>
                <a href="#top" class="back-to-top-btn" title="Scroll back to top of the collection"
                   aria-label="Back to top of page">&#8679; Top</a>
            </div>
            <p class="season-count">
                Cards this season: <span class="visible-counter">${season.seasonCount}</span>
                / ${season.cumulativeTotal}
            </p>
            <div class="table-responsive card-container-box">
                ${season.content?no_esc}
            </div>
        </div>
    </#list>

        <script src="collection-overview.js?v=${buildId!'stable'}" defer></script>
    <#else>
        <p>No collection data found.</p>
    </#if>
</main>
${footerHtml?no_esc}
</body>
</html>