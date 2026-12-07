/*
 * Shared browser helpers, loaded on every page by the footer fragment as the global "App".
 * A page's own script goes in its own file (js/<page>.js), loaded after the footer.
 *
 *   App.range                       the page's time range: {from, to, preset, query}
 *   App.fetchData(path, params)     JSON from the API through /ui/data, with from/to added
 *   App.dataUrl(path, params)       the same address as a string (for CSV download links)
 *   App.pageUrl(path, params)       a link to another page that keeps the time range
 *   App.fmt                         number, percent, dateTime, shortDateTime, time (UTC)
 *   App.colors, App.palette         the site's colors and the order series take them in
 *   App.baseChartOptions()          ECharts options every chart starts from
 *   App.chart(target, options)      draw a chart that follows the window's width
 *   App.showMessage(target, text)   text in place of a chart or table (no data, error)
 *   App.statusHtml, severityHtml, markHtml, escapeHtml   for rows built in JavaScript
 *   App.helpHtml(topic, text)       a help marker ("i") for rows built in JavaScript
 *
 * It also runs the filter bar and shows the help markers' explanations (see the end of the file).
 */
var App = (function () {
    'use strict';

    function meta(name) {
        var tag = document.querySelector('meta[name="' + name + '"]');
        return tag ? tag.content : null;
    }

    /** The range the server resolved for this page. from and to are ISO instants (UTC). */
    var range = {
        from: meta('range-from'),
        to: meta('range-to'),
        preset: meta('range-preset'),   // '24h', ..., or 'custom'
        query: meta('range-query')      // 'range=24h' or 'from=...&to=...'
    };

    function queryString(params) {
        var search = new URLSearchParams();
        Object.keys(params || {}).forEach(function (name) {
            var value = params[name];
            if (value !== null && value !== undefined && value !== '') {
                search.set(name, value);
            }
        });
        return search.toString();
    }

    /**
     * The website address that forwards to the API: dataUrl('turbines/TURB014/series')
     * is /ui/data/turbines/TURB014/series?from=...&to=... The page's from and to are
     * added unless params gives its own; pass {from: null, to: null} for an endpoint
     * that takes no range.
     */
    function dataUrl(path, params) {
        var all = Object.assign({from: range.from, to: range.to}, params);
        var query = queryString(all);
        return '/ui/data/' + String(path).replace(/^\//, '') + (query ? '?' + query : '');
    }

    /**
     * GET JSON from the API. Returns a promise of the parsed body; it rejects with an
     * Error whose message is fit to show to the user (App.showMessage).
     */
    function fetchData(path, params) {
        return fetch(dataUrl(path, params), {headers: {Accept: 'application/json'}}).then(function (response) {
            var type = response.headers.get('Content-Type') || '';
            if (response.redirected || type.indexOf('json') < 0) {
                // The session ended and the answer is the login page.
                window.location.reload();
                throw new Error('Signed out. Reloading…');
            }
            return response.json().then(function (body) {
                if (!response.ok) {
                    throw new Error(response.status === 503
                        ? 'The API is unavailable. Data cannot be shown.'
                        : (body && body.message) || 'The request failed (' + response.status + ').');
                }
                return body;
            });
        });
    }

    /** A link to another page of the site, keeping the time range: pageUrl('/turbines/TURB014'). */
    function pageUrl(path, params) {
        var extra = queryString(params);
        var query = [range.query, extra].filter(Boolean).join('&');
        return path + (query ? '?' + query : '');
    }

    // ---- Formatting. Same output as the server's Format class. Missing values show as a dash. ----

    var NO_VALUE = '–';
    var MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

    function missing(value) {
        return value === null || value === undefined || (typeof value === 'number' && isNaN(value));
    }

    function two(n) {
        return (n < 10 ? '0' : '') + n;
    }

    var fmt = {
        NO_VALUE: NO_VALUE,

        /** number(12345.678, 1) is "12,345.7". */
        number: function (value, decimals) {
            if (missing(value)) return NO_VALUE;
            var d = decimals || 0;
            return Number(value).toLocaleString('en-US', {minimumFractionDigits: d, maximumFractionDigits: d});
        },

        /** A 0-to-1 ratio as a percentage: percent(0.671, 1) is "67.1%". */
        percent: function (ratio, decimals) {
            return missing(ratio) ? NO_VALUE : fmt.number(ratio * 100, decimals) + '%';
        },

        /** "2026-12-06 20:25" (UTC) from an ISO instant or epoch milliseconds. */
        dateTime: function (value) {
            if (missing(value)) return NO_VALUE;
            var d = new Date(value);
            return d.getUTCFullYear() + '-' + two(d.getUTCMonth() + 1) + '-' + two(d.getUTCDate()) + ' ' + fmt.time(value);
        },

        /** "Dec 6 20:25" (UTC). */
        shortDateTime: function (value) {
            if (missing(value)) return NO_VALUE;
            var d = new Date(value);
            return MONTHS[d.getUTCMonth()] + ' ' + d.getUTCDate() + ' ' + fmt.time(value);
        },

        /** "20:25" (UTC). */
        time: function (value) {
            if (missing(value)) return NO_VALUE;
            var d = new Date(value);
            return two(d.getUTCHours()) + ':' + two(d.getUTCMinutes());
        }
    };

    // ---- Colors. The same values as the variables in site.css. ----

    var colors = {
        text: '#18202b',
        muted: '#55606e',
        border: '#dde1e7',
        grid: '#eceff3',
        surface: '#ffffff',
        accent: '#1558c0',
        ok: '#1a7f5a',
        warning: '#b26a00',
        critical: '#c62f3a',
        // Light fills for shaded bands on a chart: anomalies and gaps in the data.
        warningBand: 'rgba(178, 106, 0, 0.14)',
        criticalBand: 'rgba(198, 47, 58, 0.14)',
        gapBand: 'rgba(85, 96, 110, 0.12)'
    };

    /** Series colors, in the order ECharts hands them out. Status colors are kept out of it. */
    var palette = ['#1558c0', '#0e8f9a', '#7a52c7', '#c2569b', '#5f6f84', '#8a9a2d'];

    var FONT = 'system-ui, -apple-system, "Segoe UI", Roboto, "Helvetica Neue", Arial, sans-serif';
    var MONO = 'ui-monospace, SFMono-Regular, "SF Mono", Menlo, Consolas, "Liberation Mono", monospace';

    /**
     * The options every chart starts from: a UTC time axis, a value axis, a shared tooltip,
     * and the site's fonts and colors. Returns a fresh object each time; set series (and
     * anything else) on it, then pass it to App.chart. The legend is off because the
     * chartpanel fragment has a legend slot in its heading.
     */
    function baseChartOptions() {
        var axisLabel = {color: colors.muted, fontFamily: MONO, fontSize: 11};
        return {
            useUTC: true,
            animation: false,
            color: palette.slice(),
            textStyle: {fontFamily: FONT, color: colors.text},
            grid: {left: 12, right: 20, top: 28, bottom: 8, containLabel: true},
            legend: {show: false},
            tooltip: {
                trigger: 'axis',
                axisPointer: {type: 'line', lineStyle: {color: colors.muted, type: 'dashed'}},
                backgroundColor: colors.surface,
                borderColor: colors.border,
                borderWidth: 1,
                padding: [8, 10],
                textStyle: {color: colors.text, fontFamily: FONT, fontSize: 12},
                extraCssText: 'box-shadow: 0 6px 18px rgba(24, 32, 43, 0.10); border-radius: 6px;',
                valueFormatter: function (value) { return fmt.number(value, 1); }
            },
            xAxis: {
                type: 'time',
                axisLine: {lineStyle: {color: colors.border}},
                axisTick: {show: false},
                axisLabel: Object.assign({
                    hideOverlap: true,
                    // A mark at midnight names the date, any other the time of day.
                    formatter: function (value) {
                        var d = new Date(value);
                        return d.getUTCHours() === 0 && d.getUTCMinutes() === 0
                            ? MONTHS[d.getUTCMonth()] + ' ' + d.getUTCDate()
                            : fmt.time(value);
                    }
                }, axisLabel),
                splitLine: {show: false}
            },
            yAxis: {
                type: 'value',
                nameTextStyle: {color: colors.muted, fontFamily: FONT, fontSize: 11, align: 'left'},
                axisLine: {show: false},
                axisTick: {show: false},
                axisLabel: axisLabel,
                splitLine: {lineStyle: {color: colors.grid}}
            }
        };
    }

    function element(target) {
        return typeof target === 'string' ? document.getElementById(target) : target;
    }

    /**
     * Draws a chart in the element (or element id) and keeps it sized to its container.
     * Returns the ECharts instance, for setOption, event handlers or echarts.connect.
     */
    function chart(target, options) {
        var el = element(target);
        var existing = echarts.getInstanceByDom(el);
        if (existing) {
            existing.dispose();
        }
        el.textContent = '';
        var instance = echarts.init(el);
        instance.setOption(options);
        new ResizeObserver(function () { instance.resize(); }).observe(el);
        return instance;
    }

    /** Shows text in place of a chart or other content: "No data in this range", an error. */
    function showMessage(target, text) {
        var el = element(target);
        var existing = window.echarts && echarts.getInstanceByDom(el);
        if (existing) {
            existing.dispose();
        }
        el.innerHTML = '<div class="chart-message">' + escapeHtml(text) + '</div>';
    }

    // ---- Status marks for rows built in JavaScript. Same markup as fragments/status.html. ----

    var LEVEL_LABELS = {OK: 'OK', WARNING: 'Warning', CRITICAL: 'Critical'};
    var LEVEL_SHAPES = {
        OK: '<circle cx="5" cy="5" r="4.5"/>',
        WARNING: '<path d="M5 0.5 10 9.5H0z"/>',
        CRITICAL: '<rect x="0.5" y="0.5" width="9" height="9" rx="1"/>'
    };
    var UNKNOWN_SHAPE = '<circle cx="5" cy="5" r="3.5" fill="none" stroke="currentColor" stroke-width="1.5"/>';

    function levelClass(level) {
        return LEVEL_LABELS[level] ? level.toLowerCase() : 'unknown';
    }

    /** The shape alone: circle = OK, triangle = warning, square = critical. */
    function markHtml(level) {
        return '<svg class="status-mark status-' + levelClass(level) + '" width="10" height="10" viewBox="0 0 10 10"'
            + ' aria-hidden="true">' + (LEVEL_SHAPES[level] || UNKNOWN_SHAPE) + '</svg>';
    }

    /** Shape and label for a farm's or turbine's status ('OK', 'WARNING', 'CRITICAL'). */
    function statusHtml(level) {
        return '<span class="status status-' + levelClass(level) + '">' + markHtml(level)
            + '<span>' + (LEVEL_LABELS[level] || 'Unknown') + '</span></span>';
    }

    /** Filled badge for an anomaly's severity. */
    function severityHtml(level) {
        return '<span class="severity severity-' + levelClass(level) + '">' + markHtml(level)
            + '<span>' + (LEVEL_LABELS[level] || 'Unknown') + '</span></span>';
    }

    /** Always pass API text through this before putting it into innerHTML. */
    function escapeHtml(text) {
        return String(text === null || text === undefined ? '' : text)
            .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;').replace(/'/g, '&#39;');
    }

    // ---- Help markers (see fragments/help.html) ----

    /**
     * The same marker as the help fragment, for rows built in JavaScript. The text is never
     * written in a script: the template renders it into a data attribute and it is passed in
     * here (see data-help-gap in turbine.html). No text gives no marker.
     */
    function helpHtml(topic, text) {
        if (!text) {
            return '';
        }
        return '<button type="button" class="help" aria-label="Help: ' + escapeHtml(topic) + '" data-bs-title="'
            + escapeHtml(text) + '">i</button>';
    }

    // One Bootstrap tooltip for every marker, present now or added later: the listener is on
    // the body and picks out ".help". It opens on hover and on keyboard focus, and is drawn
    // at the end of the body, so a scrolling table or a panel edge cannot cut it off.
    if (window.bootstrap) {
        new bootstrap.Tooltip(document.body, {
            selector: '.help', trigger: 'hover focus', container: 'body', customClass: 'help-tip'
        });
    }

    // A click or tap focuses the marker, which opens the explanation where there is no hover
    // (touch screens; Safari does not focus a clicked button). It does nothing else: not the
    // default action of whatever the marker sits in, such as folding the fleet tree.
    document.addEventListener('click', function (event) {
        var marker = event.target.closest('.help');
        if (marker) {
            event.preventDefault();
            marker.focus();
        }
    });

    // Escape closes the explanation of the focused marker.
    document.addEventListener('keydown', function (event) {
        if (event.key === 'Escape' && event.target.matches('.help') && window.bootstrap) {
            var tip = bootstrap.Tooltip.getInstance(event.target);
            if (tip) {
                tip.hide();
            }
        }
    });

    // ---- Filter bar behavior (see fragments/filterbar.html) ----

    // A control marked data-autosubmit applies as soon as it changes.
    document.addEventListener('change', function (event) {
        if (event.target.matches('[data-autosubmit]') && event.target.form) {
            event.target.form.requestSubmit();
        }
    });

    // Keep the address short: send either the preset or from/to, never both, and no empty filters.
    document.addEventListener('submit', function (event) {
        var form = event.target;
        if (!form.matches('.filterbar')) {
            return;
        }
        var hidden = form.querySelector('input[type="hidden"][name="range"]');
        var chosen = event.submitter && event.submitter.name === 'range' ? event.submitter.value : hidden.value;
        var custom = chosen === 'custom';
        // A clicked button already carries the range, so the hidden copy is not needed.
        hidden.disabled = Boolean(event.submitter && event.submitter.name === 'range');
        form.elements.from.disabled = !custom;
        form.elements.to.disabled = !custom;
        Array.prototype.forEach.call(form.querySelectorAll('select, input:not([type="hidden"])'), function (field) {
            if (field.value === '') {
                field.disabled = true;
            }
        });
    });

    // Coming back with the browser's Back button restores the page as it was left: re-enable the fields.
    window.addEventListener('pageshow', function () {
        Array.prototype.forEach.call(document.querySelectorAll('.filterbar :disabled:not(button)'), function (field) {
            field.disabled = false;
        });
    });

    return {
        range: range,
        fetchData: fetchData,
        dataUrl: dataUrl,
        pageUrl: pageUrl,
        fmt: fmt,
        colors: colors,
        palette: palette,
        baseChartOptions: baseChartOptions,
        chart: chart,
        showMessage: showMessage,
        markHtml: markHtml,
        statusHtml: statusHtml,
        severityHtml: severityHtml,
        escapeHtml: escapeHtml,
        helpHtml: helpHtml
    };
})();
