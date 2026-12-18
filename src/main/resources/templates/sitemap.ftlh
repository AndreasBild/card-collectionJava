<!DOCTYPE html>
<html lang="en">
<head>
    ${headHtml?no_esc}
    <#if jsonLd??>${jsonLd?no_esc}</#if>
</head>
<body>
${topNavHtml?no_esc}
<main class="detail-main">
    <#if breadcrumbHtml??>${breadcrumbHtml?no_esc}</#if>
    <header class="detail-header">
        <h1>HTML Sitemap</h1>
        <p class="sub-title">An organized overview of all pages in the Juwan Howard Private Collection, grouped by season and set</p>
    </header>

    <div class="sitemap-section">
        <h2>Core Pages &amp; Collections</h2>
        <div class="sitemap-grid">
            <ul class="sitemap-list">
                <#list coreLinks as link>
                    <li><a href="${link.url}" class="plain" title="${link.text}">${link.text}</a></li>
                </#list>
            </ul>
        </div>
    </div>

    <div class="sitemap-section">
        <h2>Card Detail Pages by Season &amp; Set</h2>
        <nav class="sitemap-jump-bar" aria-label="Jump to season">
            <#list cardSeasons as season>
                <a href="#${season.id!('season-' + season?index)}" class="sitemap-jump-link" title="Jump to ${season.name}">${season.shortName!season.name} (${season.count!(season.links?size)})</a>
            </#list>
        </nav>
        <div class="sitemap-cards-container">
            <#list cardSeasons as season>
                <div class="season-group" id="${season.id!('season-' + season?index)}">
                    <h3>${season.name} (${season.count!(season.links?size)})</h3>
                    <#if season.sets?? && (season.sets?size > 0)>
                        <#list season.sets as set>
                            <div class="sitemap-set-group">
                                <h4 class="sitemap-set-title">${set.name} (${set.count!(set.links?size)})</h4>
                                <ul class="sitemap-list sitemap-card-list">
                                    <#list set.links as link>
                                        <li>
                                            <a href="${link.url}" class="plain sitemap-card-link" title="${link.text}">${link.text}</a>
                                        </li>
                                    </#list>
                                </ul>
                            </div>
                        </#list>
                    <#else>
                        <ul class="sitemap-list sitemap-card-list">
                            <#list season.links as link>
                                <li>
                                    <a href="${link.url}" class="plain sitemap-card-link" title="${link.text}">${link.text}</a>
                                </li>
                            </#list>
                        </ul>
                    </#if>
                </div>
            </#list>
        </div>
    </div>
</main>
${footerHtml?no_esc}
</body>
</html>
