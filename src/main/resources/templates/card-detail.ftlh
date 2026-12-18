<!doctype html>
<html lang="en">
<head>
    <#-- PRELOAD LCP IMAGE FIRST: Placed before CSS/JS to maximize preload scanner efficiency -->
    <#if hasFrontScan!true>
    <link rel="preload" as="image" href="${frontImgPath?replace('.avif', '-400w.avif')}" type="image/avif"
          imagesrcset="${frontImgPath?replace('.avif', '-400w.avif')} 400w, ${frontImgPath?replace('.avif', '-600w.avif')} 600w, ${frontImgPath?replace('.avif', '-900w.avif')} 900w, ${frontImgPath} 1200w"
          imagesizes="(max-width: 600px) 380px, (max-width: 1024px) 50vw, 580px"
          fetchpriority="high">
    </#if>
    ${headHtml?no_esc}
    ${jsonLd?no_esc}
    <#if prevLink??><link rel="prefetch" href="${prevLink}"></#if>
    <#if nextLink??><link rel="prefetch" href="${nextLink}"></#if>
    <#if prevLink?? || nextLink??>
    <script type="speculationrules">
    {
      "prerender": [
        {
          "source": "list",
          "urls": [<#if prevLink??>"${prevLink}"<#if nextLink??>, </#if></#if><#if nextLink??>"${nextLink}"</#if>],
          "eagerness": "moderate"
        }
      ]
    }
    </script>
    </#if>
</head>
<body>
{{CONSENT_BANNER}}
${topNavHtml?no_esc}
<main class="detail-main"
      data-card-id="${cardId}"
      data-card-stable-id="${cardStableId}"
      data-front-img="${frontImgPath}"
      data-back-img="${backImgPath}">
    <nav class="detail-nav" aria-label="Card navigation and actions">
        <div class="detail-nav-group detail-nav-navigation">
            <a id="backToOverview" title="Back To Collection Overview" href="../../${overviewPage}"
               class="detail-nav-btn detail-nav-back">
                <svg class="detail-nav-icon" viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><line x1="19" y1="12" x2="5" y2="12"></line><polyline points="12 19 5 12 12 5"></polyline></svg>
                <span>Overview</span>
            </a>
            <div class="detail-nav-segmented">
                <#if prevLink??>
                    <a id="prevCardLink" title="Previous Card Details" href="${prevLink}"
                       class="detail-nav-btn segmented-btn segmented-prev">
                        <svg class="detail-nav-icon" viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polyline points="15 18 9 12 15 6"></polyline></svg>
                        <span>Prev</span>
                    </a>
                </#if>
                <#if nextLink??>
                    <a id="nextCardLink" title="Next Card Details" href="${nextLink}"
                       class="detail-nav-btn segmented-btn segmented-next">
                        <span>Next</span>
                        <svg class="detail-nav-icon" viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polyline points="9 18 15 12 9 6"></polyline></svg>
                    </a>
                </#if>
            </div>
        </div>
        <div class="detail-nav-group detail-nav-actions">
            <button id="favBtn" type="button" title="Add to favorites" class="detail-nav-btn detail-fav-btn" onclick="toggleDetailFav()">
                <span id="favStarIcon" class="fav-icon" aria-hidden="true">☆</span>
                <span>Favorite</span>
            </button>
            <button id="shareBtn" type="button" title="Share or copy card link" class="detail-nav-btn detail-share-btn">
                <svg class="detail-nav-icon" viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="18" cy="5" r="3"></circle><circle cx="6" cy="12" r="3"></circle><circle cx="18" cy="19" r="3"></circle><line x1="8.59" y1="13.51" x2="15.42" y2="17.49"></line><line x1="15.41" y1="6.51" x2="8.59" y2="10.49"></line></svg>
                <span>Share</span>
            </button>
            <button id="compareBtn" type="button" title="Compare this card with others" class="detail-nav-btn compare-toggle-btn" onclick="toggleCompareCurrentCard(this)" 
                    data-card-id="${cardStableId}" 
                    data-card-title="${h1Title}" 
                    data-card-img="${frontImgPath}" 
                    data-card-back-img="${backImgPath}" 
                    data-card-url="${fullCardUrl}" 
                    data-card-player="${player!""}" 
                    data-card-season="${season!""}"
                    data-card-team="${team!""}"
                    data-card-company="${company!""}"
                    data-card-brand="${brand!""}"
                    data-card-theme="${theme!""}"
                    data-card-variant="${variant!""}"
                    data-card-number="${number!""}"
                    data-card-serial="${serialDisplay!""}"
                    data-card-rookie="${rookie!""}"
                    data-card-patch="${memorabilia!""}"
                    data-card-auto="${autograph!""}"
                    data-card-grade="${grading!""}">
                <svg class="detail-nav-icon" viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><line x1="12" y1="5" x2="12" y2="19"></line><line x1="5" y1="12" x2="19" y2="12"></line></svg>
                <span>Compare</span>
            </button>
            <button id="viewCompareBtn" type="button" title="View card comparison side-by-side" class="detail-nav-btn view-compare-nav-btn" onclick="openCompareModal()" style="display: none;">
                <span class="compare-icon-badge" aria-hidden="true">⚖️</span>
                <span>View Comparison (<span id="navCompareCount">0</span>)</span>
            </button>
        </div>
    </nav>
    <#if breadcrumbHtml??>${breadcrumbHtml?no_esc}</#if>
    <header class="detail-header">
        <h1>${h1Html?no_esc}</h1>
        <#if isJerseyNumber || isOneOfOne || isBookendSerial || isRefractorOrFoil || (grading != "")>
            <div class="collector-badges-row">
                <#if isJerseyNumber><span class="collector-pill pill-jersey" title="Serial number matches Juwan Howard's primary Jersey #5">&#x1F3C0; Jersey #5 Match</span></#if>
                <#if isOneOfOne><span class="collector-pill pill-one-of-one" title="Unique 1-of-1 Collectible">&#x1F451; 1-of-1 Masterpiece</span></#if>
                <#if isBookendSerial><span class="collector-pill pill-bookend" title="First (#1) or Last Serial Number in Print Run">&#x1F4D6; Bookend Serial</span></#if>
                <#if isRefractorOrFoil><span class="collector-pill pill-refractor" title="Chromium / Refractor Light Diffraction Tech">&#x2728; Chromium / Refractor</span></#if>
                <#if grading != ""><span class="collector-pill pill-grading" title="Graded by third-party census">&#x1F3C6; ${grading}</span></#if>
            </div>
        </#if>
    </header>
    <div class="ai-summary">
        <p><strong>Card Snapshot:</strong> ${aiSnapshotText?no_esc}</p>
    </div>
    <div class="card-images-container">
        <div class="card-image-wrapper">
            <div class="flip-container ${frontOrientationClass!'is-portrait'}" onclick="toggleCardFlip(event)">
                <div class="flip-card-inner">
                    <div class="flip-face-front">
                        <figure>
                            <#if hasFrontScan!true>
                            <picture>
                                <source type="image/avif"
                                        srcset="${frontImgPath?replace('.avif', '-400w.avif')} 400w, ${frontImgPath?replace('.avif', '-600w.avif')} 600w, ${frontImgPath?replace('.avif', '-900w.avif')} 900w, ${frontImgPath} 1200w"
                                        sizes="(max-width: 600px) 380px, (max-width: 1024px) 50vw, 580px">
                                <img src="${frontImgPath?replace('.avif', '-600w.avif')}"
                                     width="${frontImgWidth!600}" height="${frontImgHeight!840}"
                                     alt="${frontAlt}" title="${frontImgTitle}"
                                     fetchpriority="high" loading="eager" decoding="async" class="zoomable-img card-3d-interactive">
                            </picture>
                            <figcaption class="card-scan-caption">${frontCaption!frontAlt}</figcaption>
                            <#else>
                            <div class="missing-scan-placeholder" role="img" aria-label="${frontAlt}">
                                <span class="missing-scan-icon" aria-hidden="true">&#x1F3C0;</span>
                                <span class="missing-scan-label">Front Scan Pending Archive Upload</span>
                                <span class="missing-scan-sub">${frontAlt}</span>
                            </div>
                            <figcaption class="card-scan-caption">${frontCaption!frontAlt}</figcaption>
                            </#if>
                        </figure>
                    </div>
                    <div class="flip-face-back">
                        <figure>
                            <#if hasBackScan!true>
                            <picture>
                                <source type="image/avif"
                                        srcset="${backImgPath?replace('.avif', '-400w.avif')} 400w, ${backImgPath?replace('.avif', '-600w.avif')} 600w, ${backImgPath?replace('.avif', '-900w.avif')} 900w, ${backImgPath} 1200w"
                                        sizes="(max-width: 600px) 380px, (max-width: 1024px) 50vw, 580px">
                                <img src="${backImgPath?replace('.avif', '-600w.avif')}"
                                     width="${backImgWidth!600}" height="${backImgHeight!840}"
                                     alt="${backAlt}" title="${backImgTitle}" loading="eager" decoding="async"
                                     class="zoomable-img card-3d-interactive">
                            </picture>
                            <figcaption class="card-scan-caption">${backCaption!backAlt}</figcaption>
                            <#else>
                            <div class="missing-scan-placeholder" role="img" aria-label="${backAlt}">
                                <span class="missing-scan-icon" aria-hidden="true">&#x1F4DC;</span>
                                <span class="missing-scan-label">Back Scan Pending Archive Upload</span>
                                <span class="missing-scan-sub">${backAlt}</span>
                            </div>
                            <figcaption class="card-scan-caption">${backCaption!backAlt}</figcaption>
                            </#if>
                        </figure>
                    </div>
                </div>
                <div class="flip-icon-overlay"></div>
            </div>
            <div id="cardLoupe" class="card-grading-loupe" aria-hidden="true">
                <span class="loupe-badge">2X LOUPE</span>
                <div class="loupe-crosshair"></div>
            </div>
            <div class="card-action-bar">
                <button type="button" class="modern-button card-action-btn" id="flipActionBtn" onclick="doCardFlip()"><span class="icon">🔄</span> Flip Card</button>
                <button type="button" class="modern-button card-action-btn" id="loupeBtn" onclick="toggleLoupeMode()"><span class="icon">🔬</span> 2K Loupe</button>
            </div>
            <p class="img-caption" onclick="doCardFlip()" style="cursor: pointer;">&#x1F504; Tap Card to Flip</p>
        </div>
    </div>
    <div class="card-data">
        <table class="specs-table">
            <tr class="specs-table-header">
                <th colspan="2">Technical Specifications</th>
            </tr>
            <tr>
                <th class="specs-th">Player</th>
                <td class="specs-td">${player?no_esc}</td>
            </tr>
            <tr>
                <th class="specs-th">Season</th>
                <td class="specs-td">${season?no_esc}</td>
            </tr>
            <tr>
                <th class="specs-th">Team</th>
                <td class="specs-td">${team?no_esc}</td>
            </tr>
            <tr>
                <th class="specs-th">Manufacturer</th>
                <td class="specs-td">${company?no_esc}</td>
            </tr>
            <tr>
                <th class="specs-th">Brand</th>
                <td class="specs-td">${brand?no_esc}</td>
            </tr>
            <tr>
                <th class="specs-th">Theme</th>
                <td class="specs-td">${theme?no_esc}</td>
            </tr>
            <tr>
                <th class="specs-th">Variant</th>
                <td class="specs-td">${variant?no_esc}</td>
            </tr>
            <tr>
                <th class="specs-th">Card Number</th>
                <td class="specs-td">${number}</td>
            </tr>
            <tr>
                <th class="specs-th">Serial / Print Run</th>
                <td class="specs-td">${serialDisplay}</td>
            </tr>
            <#if packOdds?? && packOdds != "" && packOdds != "—" && packOdds != "-">
            <tr>
                <th class="specs-th">Pack Odds</th>
                <td class="specs-td">${packOdds}</td>
            </tr>
            </#if>
            <tr>
                <th class="specs-th">Rookie Card</th>
                <td class="specs-td">${rookie}</td>
            </tr>
            <tr>
                <th class="specs-th">Memorabilia</th>
                <td class="specs-td">${memorabilia}</td>
            </tr>
            <tr>
                <th class="specs-th">Autograph</th>
                <td class="specs-td">${autograph}</td>
            </tr>
            <#if grading != "">
                <tr>
                    <th class="specs-th">Grading</th>
                    <td class="specs-td">${grading}</td>
                </tr>
            </#if>
            <#if certNumber != "">
                <tr>
                    <th class="specs-th">Cert #</th>
                    <td class="specs-td">
                        <#if verificationUrl != "">
                            <a href="${verificationUrl}" target="_blank" rel="noopener noreferrer" class="specs-cert-link" title="Verify on official grader registry">#${certNumber} &#x2197;</a>
                        <#else>
                            #${certNumber}
                        </#if>
                    </td>
                </tr>
            </#if>
            <#if estimatedValueFormatted != "—">
                <tr>
                    <th class="specs-th">Est. Value</th>
                    <td class="specs-td"><strong class="specs-value-highlight">${estimatedValueFormatted}</strong></td>
                </tr>
            </#if>
            <#if (beckettValueFormatted??) && (beckettValueFormatted != "—")>
                <tr>
                    <th class="specs-th">Beckett Value (BV)</th>
                    <td class="specs-td"><strong class="specs-value-highlight">${beckettValueFormatted}</strong></td>
                </tr>
            </#if>
        </table>
    </div>

    <#if hasPricing || hasPopReport>
        <section class="collector-insights-grid full-width">
            <#if hasPricing>
                <div class="market-value-card context-card">
                    <div class="market-header">
                        <div class="market-title-group">
                            <h2 class="market-title">&#x1F4C8; Market Value &amp; Price History</h2>
                            <p class="market-subtitle">Confirmed sales &amp; valuations (eBay / PSA / Fanatics / Beckett / Self-Purchase)</p>
                        </div>
                        <#if growthPctFormatted != "">
                            <span class="growth-badge <#if isGrowthPositive>growth-positive<#else>growth-negative</#if>">
                                <#if isGrowthPositive>&#x25B2;<#else>&#x25BC;</#if> ${growthPctFormatted}
                            </span>
                        </#if>
                    </div>
                    <div class="market-metrics-grid">
                        <#if estimatedValueFormatted != "—">
                        <div class="market-metric">
                            <span class="metric-label"><#if (isBeckettEstimated?? && isBeckettEstimated)>Beckett Book Value (BV)<#else>Estimated Value (FMV)</#if></span>
                            <span class="metric-value metric-primary">${estimatedValueFormatted}</span>
                        </div>
                        </#if>
                        <#if (beckettValueFormatted??) && (beckettValueFormatted != "—") && !(isBeckettEstimated?? && isBeckettEstimated)>
                        <div class="market-metric">
                            <span class="metric-label">Beckett Book Value</span>
                            <span class="metric-value">${beckettValueFormatted}</span>
                        </div>
                        </#if>
                        <#if lastSoldPriceFormatted != "—">
                        <div class="market-metric">
                            <span class="metric-label">Last Verified Comp</span>
                            <span class="metric-value">${lastSoldPriceFormatted} <#if lastSoldDate != ""><span class="metric-sub">(${lastSoldDate})</span></#if></span>
                        </div>
                        </#if>
                        <#if purchasePriceFormatted != "—">
                        <div class="market-metric">
                            <span class="metric-label">Acquisition Cost</span>
                            <span class="metric-value">${purchasePriceFormatted}</span>
                        </div>
                        </#if>
                    </div>
                    <#if hasPriceHistory>
                        <div class="sparkline-wrapper">
                            <div class="sparkline-container">
                                ${sparklineSvg?no_esc}
                            </div>
                            <div class="sparkline-axis">
                                <span>${priceHistory[0].date()}</span>
                                <span>Trend</span>
                                <span>${priceHistory[priceHistory?size - 1].date()}</span>
                            </div>
                        </div>
                        <div class="recent-comps-table-wrapper">
                            <table class="recent-comps-table">
                                <thead>
                                    <tr>
                                        <th>Date</th>
                                        <th>Grade</th>
                                        <th>Price</th>
                                        <th>Source</th>
                                    </tr>
                                </thead>
                                <tbody>
                                    <#list priceHistory as p>
                                    <tr>
                                        <td>${p.date()}</td>
                                        <td><span class="comp-grade-pill">${p.grade()!"Raw"}</span></td>
                                        <td class="comp-price">${p.formattedPrice()}</td>
                                        <td class="comp-source">${p.source()!"Comp"}</td>
                                    </tr>
                                    </#list>
                                </tbody>
                            </table>
                        </div>
                    </#if>
                    <div class="live-comps-actions">
                        <#if point130Url?? && point130Url != "">
                            <a href="${point130Url}" target="_blank" rel="noopener noreferrer" class="comp-lookup-btn point130-btn" title="Search cleared eBay Best Offer sales on 130point.com">
                                🔍 130point Comps &nearr;
                            </a>
                        </#if>
                        <#if ebaySoldUrl?? && ebaySoldUrl != "">
                            <a href="${ebaySoldUrl}" target="_blank" rel="noopener noreferrer" class="comp-lookup-btn ebay-sold-btn" title="Search completed & sold auctions on eBay">
                                🛒 eBay Sold &nearr;
                            </a>
                        </#if>
                        <#if psaAprUrl?? && psaAprUrl != "">
                            <a href="${psaAprUrl}" target="_blank" rel="noopener noreferrer" class="comp-lookup-btn psa-apr-btn" title="Search PSA Auction Prices Realized">
                                🏛️ PSA APR &nearr;
                            </a>
                        </#if>
                        <#if fanaticsUrl?? && fanaticsUrl != "">
                            <a href="${fanaticsUrl}" target="_blank" rel="noopener noreferrer" class="comp-lookup-btn fanatics-btn" title="Search Fanatics Collect completed auctions">
                                🎯 Fanatics Collect &nearr;
                            </a>
                        </#if>
                    </div>
                </div>
            </#if>

            <#if hasPopReport>
                <div class="pop-report-card context-card">
                    <div class="pop-report-header">
                        <div class="pop-title-group">
                            <h2 class="pop-title">&#x1F3DB;&#xFE0F; Graded Population Census</h2>
                            <p class="pop-subtitle">Third-party population report &amp; registry verification</p>
                        </div>
                        <#if grading != ""><span class="pop-grade-badge">${grading}</span></#if>
                    </div>
                    <div class="pop-metrics-grid">
                        <#if popTotal != "">
                        <div class="pop-metric">
                            <span class="pop-metric-num">${popTotal}</span>
                            <span class="pop-metric-label">Total Population</span>
                        </div>
                        </#if>
                        <#if popHigher != "">
                        <div class="pop-metric">
                            <span class="pop-metric-num <#if popHigher == "0">pop-top-grade</#if>"><#if popHigher == "0">None (Pop 1 / Top)<#else>${popHigher}</#if></span>
                            <span class="pop-metric-label">Graded Higher</span>
                        </div>
                        </#if>
                        <#if certNumber != "">
                        <div class="pop-metric cert-metric">
                            <span class="pop-metric-num cert-num">#${certNumber}</span>
                            <span class="pop-metric-label">Cert Number</span>
                        </div>
                        </#if>
                        <#if popTotal == "" && popHigher == "" && (grading != "")>
                        <div class="pop-metric">
                            <span class="pop-metric-num">${grading}</span>
                            <span class="pop-metric-label">Certified Grade</span>
                        </div>
                        </#if>

                    </div>
                    <#if verificationUrl != "">
                    <div class="pop-verify-action">
                        <a href="${verificationUrl}" target="_blank" rel="noopener noreferrer" class="modern-button verify-btn">
                            <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"></path></svg>
                            <span>Verify Official Registry Certificate</span>
                            <svg viewBox="0 0 24 24" width="14" height="14" fill="none" stroke="currentColor" stroke-width="2"><line x1="7" y1="17" x2="17" y2="7"></line><polyline points="7 7 17 7 17 17"></polyline></svg>
                        </a>
                    </div>
                    </#if>
                </div>
            </#if>
        </section>
    </#if>
    
    <section class="share-snippets-section context-card full-width">
        <h2>&#x1F4AC; Community & Forum Sharing</h2>
        <p class="share-subtitle">Instantly copy formatted BBCode or Markdown snippets to share this card scan on Blowout Cards, Reddit (r/sportscards), or Discord.</p>
        <div class="snippet-grid">
            <div class="snippet-group">
                <label for="bbcode-input"><strong>Blowout Cards / BBCode:</strong></label>
                <div class="snippet-input-wrapper">
                    <input type="text" id="bbcode-input" readonly value="${bbCode}">
                    <button class="modern-button copy-snippet-btn" onclick="copySnippet('bbcode-input', this)">Copy BBCode</button>
                </div>
            </div>
            <div class="snippet-group">
                <label for="markdown-input"><strong>Reddit / Markdown:</strong></label>
                <div class="snippet-input-wrapper">
                    <input type="text" id="markdown-input" readonly value="${markdownCode}">
                    <button class="modern-button copy-snippet-btn" onclick="copySnippet('markdown-input', this)">Copy Markdown</button>
                </div>
            </div>
            <div class="snippet-group">
                <label for="directurl-input"><strong>Direct Image Scan URL:</strong></label>
                <div class="snippet-input-wrapper">
                    <input type="text" id="directurl-input" readonly value="${fullImageUrl}">
                    <button class="modern-button copy-snippet-btn" onclick="copySnippet('directurl-input', this)">Copy Image Link</button>
                </div>
            </div>
        </div>
    </section>

    <#if (hobbyTrivia != "") || (techTrivia != "") || (playerHighlights != "") || (eraContext != "") || (cardBackText != "")>
        <section class="context-section">
            <h2 class="context-section-title">&#x1F4CA; Collector Insights & Card Highlights</h2>
            <div class="context-engine">
                <#if hobbyTrivia != "">
                    <div class="context-card">
                        <h3>&#x1F3C6; Hobby Significance</h3>
                        <p>${hobbyTrivia?no_esc}</p>
                    </div>
                </#if>

                <#if techTrivia != "">
                    <div class="context-card">
                        <h3>&#x2692;&#xFE0F; Card Technology</h3>
                        <p>${techTrivia?no_esc}</p>
                    </div>
                </#if>

                <#if playerHighlights != "">
                    <div class="context-card">
                        <h3>&#x1F4C8; Player Performance & Team</h3>
                        <p>${playerHighlights?no_esc}</p>
                    </div>
                </#if>

                <#if eraContext != "">
                    <div class="context-card">
                        <h3><#if eraTitle??>${eraTitle?no_esc}<#else>&#x1F3C0; Era & Pop Culture</#if></h3>
                        <p>${eraContext?no_esc}</p>
                    </div>
                </#if>

                <#if cardBackText != "">
                    <div class="card-back-text-container full-width">
                        <div class="card-back-text-header">
                            <span>&#x1F4DC; Original Card Back Transcription</span>
                            <span class="verified-badge">Verified via AI-OCR</span>
                        </div>
                        <pre class="card-back-content">${cardBackText}</pre>
                    </div>
                </#if>

                <#if externalLinks?? && (externalLinks?size > 0)>
                    <div class="context-card full-width external-references-card">
                        <h3>&#x1F517; Collector Reference Profiles & History</h3>
                        <div class="external-pills-wrapper">
                            <#list externalLinks as link>
                                <a href="${link.url}" target="_blank" rel="noopener" class="external-link-pill" title="Explore ${link.name}">
                                     ${link.name?no_esc} &nearr;
                                </a>
                            </#list>
                        </div>
                    </div>
                </#if>
            </div>
        </section>
    </#if>
    <#if relatedCards?? && (relatedCards?size > 0)>
        <section class="related-cards-section">
            <h2>&#x1F48E; Related Chase Cards in Collection</h2>
            <p class="related-cards-subtitle">Explore similar parallel variants, card technology, and basketball era highlights.</p>
            <div class="related-cards-grid">
                <#list relatedCards as card>
                    <a href="${card.url}" class="related-card-item" title="${card.title}" aria-label="${card.title}">
                        <div class="related-card-thumb-wrapper">
                            <figure>
                                <#if (card.hasFrontScan!'true') == 'true'>
                                <picture>
                                <source type="image/avif"
                                        srcset="${(card.imgBase)???then(card.imgBase, card.thumbAvif?replace('-400w.avif', ''))}-200w.avif 200w,
                                                ${(card.imgBase)???then(card.imgBase, card.thumbAvif?replace('-400w.avif', ''))}-400w.avif 400w,
                                                ${(card.imgBase)???then(card.imgBase, card.thumbAvif?replace('-400w.avif', ''))}-600w.avif 600w"
                                        sizes="(max-width: 600px) 140px, 180px">
                                <img src="${(card.imgBase)???then(card.imgBase + '-200w.avif', card.thumbAvif?replace('-400w.avif', '-200w.avif'))}"
                                     srcset="${(card.imgBase)???then(card.imgBase, card.thumbAvif?replace('-400w.avif', ''))}-200w.avif 200w,
                                             ${(card.imgBase)???then(card.imgBase, card.thumbAvif?replace('-400w.avif', ''))}-400w.avif 400w"
                                     sizes="(max-width: 600px) 140px, 180px"
                                     alt="${card.alt!card.title}" title="${card.imgTitle!card.alt!card.title}" loading="lazy" decoding="async" width="180" height="252" class="related-card-thumb">
                                </picture>
                                <#else>
                                <div class="related-card-placeholder" role="img" aria-label="${card.alt!card.title}">&#x1F3C0; Scan Pending</div>
                                </#if>
                                <figcaption>${card.alt!card.title}</figcaption>
                            </figure>
                        </div>
                        <div class="related-card-info">
                            <span class="related-card-tag">${card.variant?no_esc}</span>
                            <h3 class="related-card-title">${card.title?no_esc}</h3>
                            <span class="related-card-meta">${card.season} &bull; ${card.brand}</span>
                        </div>
                    </a>
                </#list>
            </div>
        </section>
    </#if>
    <section class="vote-section">
        <h2>Collector Sentiment</h2>
        <div id="consent-needed-warning" class="consent-needed-warning" style="display: none; background: rgba(212, 175, 55, 0.12); border: 1px solid var(--accent-gold); color: var(--text-primary); padding: 16px; border-radius: var(--radius-md); margin: 0 auto 20px auto; max-width: 550px; text-align: center; font-size: 0.95rem;">
            ⚠️ <strong>Consent required:</strong> Please accept website preferences to rate and like cards.
            <div style="margin-top: 12px; display: flex; gap: 10px; justify-content: center; flex-wrap: wrap;">
                <button id="inline-consent-accept" type="button" onclick="if(window.setConsent){window.setConsent('accepted');}else{localStorage.setItem('user_consent','accepted');const w=document.getElementById('consent-needed-warning');if(w)w.style.display='none';window.dispatchEvent(new Event('consent-given'));}" class="modern-button confirm-btn" style="padding: 6px 18px; font-size: 0.9rem;" title="Accept">Accept</button>
                <button id="inline-consent-reject" type="button" onclick="if(window.setConsent){window.setConsent('rejected');}else{localStorage.setItem('user_consent','rejected');const w=document.getElementById('consent-needed-warning');if(w)w.style.display='none';}" class="modern-button cancel-btn" style="padding: 6px 18px; font-size: 0.9rem;" title="Decline">Decline</button>
            </div>
        </div>
        <div class="vote-container" data-card-id="${cardId}">
            <button id="like-btn" title="I like this card" class="vote-btn like">
                <span class="icon">👍</span> <span class="label">Like</span> <span id="like-count" class="count">0</span>
            </button>
            <button id="dislike-btn" title="I dislike this card" class="vote-btn dislike">
                <span class="icon">👎</span> <span class="label">Dislike</span> <span id="dislike-count"
                                                                                     class="count">0</span>
            </button>
        </div>
        <div class="rating-stars-wrapper">
            <h3>Rate this Card</h3>
            <div class="rating-scale-legend">
                <span class="scale-point min-point">← 0.5 ★ (Lowest)</span>
                <span class="scale-point max-point">5.0 ★ (Highest) →</span>
            </div>
            <div class="rating-interaction-container">
                <div class="star-rating" id="interactive-stars">
                    <input type="radio" id="star5" name="rating" value="5"/><label class="full" for="star5"
                                                                                   title="5.0 ★ (Exceptional - Highest Rating)"></label>
                    <input type="radio" id="star4half" name="rating" value="4.5"/><label class="half" for="star4half"
                                                                                         title="4.5 ★ (Very Good)"></label>
                    <input type="radio" id="star4" name="rating" value="4"/><label class="full" for="star4"
                                                                                   title="4.0 ★ (Good)"></label>
                    <input type="radio" id="star3half" name="rating" value="3.5"/><label class="half" for="star3half"
                                                                                         title="3.5 ★ (Nice)"></label>
                    <input type="radio" id="star3" name="rating" value="3"/><label class="full" for="star3"
                                                                                   title="3.0 ★ (Average)"></label>
                    <input type="radio" id="star2half" name="rating" value="2.5"/><label class="half" for="star2half"
                                                                                         title="2.5 ★ (Ok)"></label>
                    <input type="radio" id="star2" name="rating" value="2"/><label class="full" for="star2"
                                                                                   title="2.0 ★ (Acceptable)"></label>
                    <input type="radio" id="star1half" name="rating" value="1.5"/><label class="half" for="star1half"
                                                                                         title="1.5 ★ (Not Good)"></label>
                    <input type="radio" id="star1" name="rating" value="1"/><label class="full" for="star1"
                                                                                   title="1.0 ★ (Poor)"></label>
                    <input type="radio" id="star0half" name="rating" value="0.5"/><label class="half" for="star0half"
                                                                                         title="0.5 ★ (Very Poor - Lowest Rating)"></label>
                </div>
                <div id="rating-value-label" class="rating-label">Hover stars (0.5 = Lowest, 5.0 = Highest)</div>
            </div>
            <div id="rating-confirmation" class="rating-confirmation" style="display: none;">
                <p>Selected: <span id="selected-rating-text" class="highlight-rating-text">5.0</span> Stars (<span id="selected-rating-desc">Exceptional</span>). Confirm submission?</p>
                <div class="confirmation-buttons">
                    <button id="submit-rating-btn" class="modern-button confirm-btn" title="Submit Rating">Submit Rating</button>
                    <button id="cancel-rating-btn" class="cancel-btn" title="Cancel Rating">Cancel</button>
                </div>
            </div>
            <div class="aggregate-rating">
                <div class="aggregate-stars-container">
                    <div class="stars-outer">
                        <div class="stars-inner" id="stars-inner-width" style="width: ${(initialRatingPercentage)!0}%;"></div>
                    </div>
                    <span class="rating-number"><span id="average-rating">${(initialRatingAverage)!"0.0"}</span> / 5.0</span>
                </div>
                <p class="rating-count-text">(<span id="rating-count">${(initialRatingCount)!0}</span> Collector Ratings)</p>
            </div>
        </div>
    </section>
    <section class="faq-section" id="faq-section">
        <h2>Collector FAQs</h2>
        ${faqHtml?no_esc}
    </section>
    <#if (sameBrandCards?? && (sameBrandCards?size > 0)) || (sameCompanyCards?? && (sameCompanyCards?size > 0))>
    <section class="seo-showcase-footer" aria-label="Related Brand & Manufacturer Cards">
        <div class="seo-showcase-container">
            <div class="seo-showcase-grid">
                <#if sameBrandCards?? && (sameBrandCards?size > 0)>
                <div class="seo-showcase-col">
                    <h2 class="seo-showcase-title">${sameBrandTitle}</h2>
                    <ul class="seo-showcase-list">
                        <#list sameBrandCards as item>
                        <li class="seo-showcase-item">
                            <a href="${item.url}" title="View details for ${item.title}" class="plain seo-showcase-link">${item.title}</a>
                        </li>
                        </#list>
                    </ul>
                </div>
                </#if>
                <#if sameCompanyCards?? && (sameCompanyCards?size > 0)>
                <div class="seo-showcase-col">
                    <h2 class="seo-showcase-title">${sameCompanyTitle}</h2>
                    <ul class="seo-showcase-list">
                        <#list sameCompanyCards as item>
                        <li class="seo-showcase-item">
                            <a href="${item.url}" title="View details for ${item.title}" class="plain seo-showcase-link">${item.title}</a>
                        </li>
                        </#list>
                    </ul>
                </div>
                </#if>
            </div>
        </div>
    </section>
    </#if>
    ${footerHtml?no_esc}
</main>
<div id="toastNotification" class="toast-notification" aria-live="polite">
    <span class="toast-icon">✨</span>
    <span id="toastMessage" class="toast-text">Link copied to clipboard!</span>
</div>
<script src="../../card-detail.js?v=${buildId!'stable'}" defer></script>
</body>
</html>