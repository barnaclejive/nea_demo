/*
 * Turbine drill-down (turbine.html). Three parts:
 *   1. the fleet tree's filter box;
 *   2. the three stacked charts, drawn from ONE call to /turbines/{code}/series, sharing
 *      zoom and cursor, with anomalies and missing data shaded;
 *   3. "Load older" for the readings table.
 */
(function () {
    'use strict';

    var page = document.getElementById('turbinePage');
    var code = page.dataset.code;
    var ratedKw = Number(page.dataset.ratedKw) || null;
    var gearboxLimit = Number(page.dataset.gearboxLimit) || null;
    var pitchLimit = Number(page.dataset.pitchLimit) || null;

    var TYPE_LABELS = {
        GEARBOX_OVERHEAT: 'Gearbox overheating',
        ZERO_OUTPUT_IN_WIND: 'Zero output in wind',
        PITCH_SPIKE: 'Blade pitch spike'
    };
    // Short names written on the shaded bands, so the type does not depend on color.
    var TYPE_SHORT = {GEARBOX_OVERHEAT: 'Heat', ZERO_OUTPUT_IN_WIND: 'Zero', PITCH_SPIKE: 'Pitch'};

    // The fleet tree beside the charts is handled by fleet-tree.js.

    // ---------- 2. Charts ----------

    var CHART_IDS = ['powerChart', 'windChart', 'tempChart'];
    var RESOLUTIONS = {RAW: '5-minute readings', HOURLY: 'hourly averages', DAILY: 'daily averages'};
    var LEFT_COLOR = App.palette[0];
    var RIGHT_COLOR = App.palette[2];
    // The same margins on all three charts, so their time axes line up exactly.
    var GRID = {left: 56, right: 56, top: 26, bottom: 26, containLabel: false};

    function time(iso) {
        return new Date(iso).getTime();
    }

    /**
     * The points in time order, with an empty point at the start of every gap. An empty
     * point has no values, which breaks the line there instead of drawing across the gap.
     */
    function pointsWithGaps(series) {
        var byTime = {};
        series.points.forEach(function (p) { byTime[time(p.t)] = p; });
        series.gaps.forEach(function (gap) {
            var start = time(gap.from);
            if (!byTime[start] || !byTime[start].readingCount) {
                byTime[start] = {t: gap.from, readingCount: 0};
            }
        });
        return Object.keys(byTime).map(Number).sort(function (a, b) { return a - b; })
            .map(function (t) { return byTime[t]; });
    }

    function column(points, field) {
        return points.map(function (p) {
            var value = p[field];
            return [time(p.t), value === undefined ? null : value];
        });
    }

    /**
     * Shaded intervals for the charts. A point stands for the bucket that starts at its
     * time (5 minutes, an hour or a day), so an interval is snapped to whole buckets and
     * drawn centered on the points it covers; otherwise a 5-minute event would be
     * invisible on a 30-day chart. Anomalies that then touch are merged into one band.
     */
    function shadedBands(series) {
        var bucket = series.bucketSeconds * 1000;
        var half = bucket / 2;

        function snap(t) {
            return Math.floor(t / bucket) * bucket;
        }

        var gaps = series.gaps.map(function (gap) {
            return {from: time(gap.from) - half, to: time(gap.to) - half};
        });

        var anomalies = [];
        series.anomalies.slice().sort(function (a, b) { return time(a.startedAt) - time(b.startedAt); })
            .forEach(function (a) {
                var band = {from: snap(time(a.startedAt)) - half, to: snap(time(a.endedAt)) + half, events: [a]};
                var last = anomalies[anomalies.length - 1];
                if (last && band.from <= last.to) {
                    last.to = Math.max(last.to, band.to);
                    last.events.push(a);
                } else {
                    anomalies.push(band);
                }
            });
        return {gaps: gaps, anomalies: anomalies};
    }

    function distinct(values) {
        return values.filter(function (value, i) { return values.indexOf(value) === i; });
    }

    /**
     * ECharts markArea for the bands: anomalies solid-edged and labelled, gaps dashed-edged and grey.
     * With many anomalies (a long range) full-width labelled bands would cover the chart, so each
     * is drawn as a thin line at its point instead; the tooltip and the list below name them.
     */
    function markArea(bands, bucketMs) {
        var crowded = bands.anomalies.length > 24;
        var areas = bands.gaps.map(function (gap) {
            return [{
                xAxis: gap.from,
                itemStyle: {color: App.colors.gapBand, borderColor: App.colors.muted, borderWidth: 1, borderType: 'dashed'}
            }, {xAxis: gap.to}];
        });
        bands.anomalies.forEach(function (band) {
            var critical = band.events.some(function (a) { return a.severity === 'CRITICAL'; });
            var color = critical ? App.colors.critical : App.colors.warning;
            var style = {color: critical ? App.colors.criticalBand : App.colors.warningBand, borderColor: color, borderWidth: 1};
            if (crowded) {
                // One zero-width area (drawn as a line) at each point the band covers.
                for (var t = band.from + bucketMs / 2; t < band.to; t += bucketMs) {
                    areas.push([{xAxis: t, itemStyle: style}, {xAxis: t}]);
                }
                return;
            }
            areas.push([{
                xAxis: band.from,
                name: distinct(band.events.map(function (a) { return TYPE_SHORT[a.type] || a.type; })).join('+'),
                itemStyle: style,
                label: {position: 'insideTop', distance: 2, color: color, fontSize: 10, fontWeight: 600}
            }, {xAxis: band.to}]);
        });
        return {silent: true, data: areas};
    }

    function line(name, data, color, extra) {
        return Object.assign({
            name: name, type: 'line', data: data, color: color,
            showSymbol: false, lineStyle: {width: 1.5}, emphasis: {disabled: true}
        }, extra);
    }

    /** A horizontal reference line (rated power, an anomaly limit) attached to a series. */
    function referenceLine(value, text, color, type, labelPosition) {
        return {
            silent: true, symbol: 'none',
            lineStyle: {color: color, type: type, width: 1},
            label: {formatter: text, position: labelPosition, color: color, fontSize: 10},
            data: [{yAxis: value}]
        };
    }

    /** Text for the tooltip: every series at the cursor, then what is known about that moment. */
    function tooltipFormatter(series, bands, pointAt, units) {
        return function (params) {
            if (!params.length) {
                return '';
            }
            var t = params[0].axisValue;
            var heading = App.fmt.dateTime(t) + ' UTC';
            if (series.resolution === 'HOURLY') { heading += ' · hour from'; }
            if (series.resolution === 'DAILY') { heading = heading.slice(0, 10) + ' UTC · whole day'; }
            var html = '<div class="tip-time">' + heading + '</div>';
            params.forEach(function (item) {
                var unit = units[item.seriesName] || '';
                html += '<div class="tip-row"><span class="tip-key" style="color:' + item.color + '"></span>'
                    + App.escapeHtml(item.seriesName)
                    + '<span class="tip-value">' + App.fmt.number(item.value[1], 1) + (item.value[1] === null ? '' : unit)
                    + '</span></div>';
            });
            var point = pointAt[t];
            if (point && !point.readingCount) {
                html += '<div class="tip-note">No reading received</div>';
            } else if (point && series.resolution !== 'RAW') {
                html += '<div class="tip-note">' + point.readingCount + ' of ' + point.expectedCount + ' readings received</div>';
            }
            bands.anomalies.forEach(function (band) {
                if (t >= band.from && t < band.to) {
                    band.events.forEach(function (a) {
                        html += '<div class="tip-note"><strong>' + App.escapeHtml(TYPE_LABELS[a.type] || a.type) + '</strong> '
                            + App.fmt.shortDateTime(a.startedAt) + ', ' + a.durationMinutes + ' min: '
                            + App.escapeHtml(a.description) + '</div>';
                    });
                }
            });
            return html;
        };
    }

    /** Options shared by the three charts; each then adds its y-axes and series. */
    function chartOptions(context, isLast) {
        var options = App.baseChartOptions();
        options.grid = Object.assign({}, GRID, isLast ? {bottom: 62} : null);
        options.xAxis.min = context.from;
        options.xAxis.max = context.to;
        options.tooltip.formatter = context.tooltip;
        options.tooltip.confine = true;
        // Every chart has the same two zoom components (same ids), so echarts.connect can
        // replay a zoom on the other two. Only the last chart shows the slider.
        options.dataZoom = [
            {id: 'drag', type: 'inside', xAxisIndex: 0, filterMode: 'none', zoomOnMouseWheel: 'ctrl', moveOnMouseWheel: false},
            {
                id: 'slider', type: 'slider', xAxisIndex: 0, filterMode: 'none', show: isLast,
                height: 20, bottom: 8, showDataShadow: false, brushSelect: false,
                borderColor: App.colors.border, fillerColor: 'rgba(21, 88, 192, 0.10)',
                textStyle: {color: App.colors.muted, fontSize: 10},
                labelFormatter: function (value) { return App.fmt.shortDateTime(value); }
            }
        ];
        return options;
    }

    function valueAxis(name, color, extra) {
        var axis = App.baseChartOptions().yAxis;
        axis.name = name;
        axis.nameTextStyle = {color: color, fontSize: 10};
        axis.nameGap = 10;
        axis.axisLabel.color = color;
        return Object.assign(axis, extra);
    }

    /** Rounds an axis end outwards to a multiple of step, so the limit lines are always inside. */
    function atLeast(limit, step) {
        return function (extent) {
            return Math.ceil(Math.max(extent.max, limit === null ? extent.max : limit * 1.04) / step) * step;
        };
    }

    function drawCharts(series) {
        document.getElementById('resolutionLabel').textContent = RESOLUTIONS[series.resolution] || series.resolution;
        showCompleteness(series);
        if (!series.points.length) {
            CHART_IDS.forEach(function (id) { App.showMessage(id, 'No readings from this turbine in this range'); });
            return;
        }

        var rollup = series.resolution !== 'RAW';
        var points = pointsWithGaps(series);
        var bands = shadedBands(series);
        var pointAt = {};
        points.forEach(function (p) { pointAt[time(p.t)] = p; });
        var units = {
            'Actual': ' kW', 'Expected': ' kW', 'Wind speed': ' m/s', 'Rotor speed': ' RPM',
            'Gearbox': ' °C', 'Gearbox max': ' °C', 'Pitch': '°', 'Pitch max': '°'
        };
        var context = {
            from: Math.min(time(App.range.from), time(points[0].t)),
            to: time(App.range.to),
            tooltip: tooltipFormatter(series, bands, pointAt, units)
        };
        var areas = markArea(bands, series.bucketSeconds * 1000);

        // (a) Power: actual against expected, with the rated power as a ceiling.
        var power = chartOptions(context, false);
        power.yAxis = valueAxis('kW', App.colors.muted, {min: 0, max: atLeast(ratedKw, 500)});
        power.series = [
            line('Actual', column(points, 'powerKw'), LEFT_COLOR, {
                markArea: areas,
                markLine: ratedKw === null ? undefined
                    : referenceLine(ratedKw, 'rated ' + App.fmt.number(ratedKw, 0) + ' kW', App.colors.muted, 'dotted', 'insideStartTop')
            }),
            line('Expected', column(points, 'expectedPowerKw'), App.colors.muted, {lineStyle: {width: 1.2, type: 'dashed'}})
        ];

        // (b) Wind speed (left axis) and rotor speed (right axis).
        var wind = chartOptions(context, false);
        wind.yAxis = [
            valueAxis('m/s', LEFT_COLOR, {min: 0}),
            valueAxis('RPM', RIGHT_COLOR, {min: 0, alignTicks: true, splitLine: {show: false}})
        ];
        wind.series = [
            line('Wind speed', column(points, 'windMs'), LEFT_COLOR, {markArea: areas}),
            line('Rotor speed', column(points, 'rotorRpm'), RIGHT_COLOR, {yAxisIndex: 1})
        ];

        // (c) Gearbox temperature (left) and blade pitch (right), each with its anomaly limit.
        //     For hourly and daily averages the bucket maximums are drawn too, so a spike
        //     that an average would hide still shows.
        var temp = chartOptions(context, true);
        temp.yAxis = [
            valueAxis('°C', LEFT_COLOR, {min: 0, max: atLeast(gearboxLimit, 20)}),
            valueAxis('°', RIGHT_COLOR, {min: 0, max: atLeast(pitchLimit, 10), splitLine: {show: false}})
        ];
        temp.series = [
            line('Gearbox', column(points, 'gearboxTempC'), LEFT_COLOR, {
                markArea: areas,
                markLine: gearboxLimit === null ? undefined
                    : referenceLine(gearboxLimit, 'limit ' + gearboxLimit + ' °C', LEFT_COLOR, 'dashed', 'insideStartTop')
            }),
            line('Pitch', column(points, 'pitchDeg'), RIGHT_COLOR, {
                yAxisIndex: 1,
                markLine: pitchLimit === null ? undefined
                    : referenceLine(pitchLimit, 'limit ' + pitchLimit + '°', RIGHT_COLOR, 'dashed', 'insideEndTop')
            })
        ];
        if (rollup) {
            var dotted = {lineStyle: {width: 1.2, type: 'dotted'}};
            temp.series.push(line('Gearbox max', column(points, 'gearboxTempMaxC'), LEFT_COLOR, dotted));
            temp.series.push(line('Pitch max', column(points, 'pitchMaxDeg'), RIGHT_COLOR, Object.assign({yAxisIndex: 1}, dotted)));
            document.getElementById('maxLegend').hidden = false;
        }

        var charts = [App.chart('powerChart', power), App.chart('windChart', wind), App.chart('tempChart', temp)];
        echarts.connect(charts); // one cursor and one zoom for all three
        charts.forEach(function (chart) {
            chart.getZr().on('dblclick', function () {
                charts.forEach(function (each) {
                    each.dispatchAction({type: 'dataZoom', dataZoomId: 'drag', start: 0, end: 100});
                });
            });
        });
    }

    /** "283 of 288 readings received (98.3%) · 5 missing", worked out from the series itself. */
    function showCompleteness(series) {
        var received = 0;
        var expected = 0;
        series.points.forEach(function (p) {
            received += p.readingCount || 0;
            expected += p.expectedCount || 0;
        });
        if (series.resolution === 'RAW') {
            // Raw points are the readings that exist; the gaps are the 5-minute slots that do not.
            series.gaps.forEach(function (gap) { expected += (time(gap.to) - time(gap.from)) / 300000; });
        }
        var text = 'No readings expected in this range';
        if (expected > 0) {
            text = App.fmt.number(received) + ' of ' + App.fmt.number(expected) + ' readings received ('
                + App.fmt.percent(received / expected, 1) + ') · ' + App.fmt.number(expected - received) + ' missing';
        }
        document.getElementById('completenessLine').textContent = text;
    }

    // 750 points lets 30 days be drawn as hourly averages (720 points) rather than daily ones.
    App.fetchData('turbines/' + encodeURIComponent(code) + '/series', {maxPoints: 750})
        .then(drawCharts)
        .catch(function (error) {
            CHART_IDS.forEach(function (id) { App.showMessage(id, error.message); });
        });

    // ---------- 3. Readings table: "Load older" ----------

    var PAGE_SIZE = 100;
    var SLOT_MS = 5 * 60 * 1000;
    var rows = document.getElementById('readingRows');
    var loadOlder = document.getElementById('loadOlder');

    function cell(text, className) {
        return '<td class="' + className + '">' + text + '</td>';
    }

    function numberCells(values) {
        return values.map(function (value) { return cell(App.fmt.number(value, 1), 'num'); }).join('');
    }

    /** A "No reading received" row for the missing slots between two readings; same as turbine.html. */
    function gapRowHtml(newerTs, olderTs) {
        var missing = Math.round((newerTs - olderTs) / SLOT_MS) - 1;
        if (missing <= 0) {
            return '';
        }
        var dashes = new Array(9).join(cell(App.fmt.NO_VALUE, 'num')); // 8 cells
        return '<tr class="row-gap">' + cell(App.fmt.dateTime(newerTs - SLOT_MS), 'mono') + dashes
            + '<td><span>No reading received' + (missing > 1 ? ' · ' + missing + ' in a row' : '') + '</span> '
            + App.helpHtml('No reading received', rows.dataset.helpGap) + '</td></tr>';
    }

    /** The same row as the server renders in turbine.html. */
    function readingRowHtml(r) {
        var flags = (r.anomalyTypes || []).map(function (type) {
            return '<span class="flag flag-anomaly">' + App.escapeHtml(TYPE_LABELS[type] || type) + '</span>';
        });
        if (r.late) {
            flags.push('<span class="flag flag-late">Late</span>');
        }
        return '<tr' + (r.anomalyTypes && r.anomalyTypes.length ? ' class="row-anomaly"' : '') + '>'
            + cell(App.fmt.dateTime(r.ts), 'mono')
            + cell(App.fmt.dateTime(r.receivedAt), 'mono')
            + cell(r.delayMinutes === null ? App.fmt.NO_VALUE : r.delayMinutes + ' min', r.late ? 'num late' : 'num')
            + numberCells([r.powerKw, r.expectedPowerKw, r.windMs, r.rotorRpm, r.pitchDeg, r.gearboxTempC])
            + '<td>' + flags.join(' ') + '</td></tr>';
    }

    if (loadOlder) {
        loadOlder.addEventListener('click', function () {
            var message = document.getElementById('readingsMessage');
            var count = document.getElementById('readingCount');
            loadOlder.disabled = true;
            message.textContent = '';
            // Keyset paging: the cursor from the previous page goes back as "before".
            App.fetchData('turbines/' + encodeURIComponent(code) + '/readings', {before: rows.dataset.cursor, limit: PAGE_SIZE})
                .then(function (result) {
                    var newer = time(rows.dataset.oldest);
                    var html = '';
                    result.items.forEach(function (r) {
                        html += gapRowHtml(newer, time(r.ts)) + readingRowHtml(r);
                        newer = time(r.ts);
                    });
                    rows.insertAdjacentHTML('beforeend', html);
                    rows.dataset.oldest = new Date(newer).toISOString();
                    count.textContent = Number(count.textContent) + result.items.length;
                    if (result.nextCursor) {
                        rows.dataset.cursor = result.nextCursor;
                        loadOlder.disabled = false;
                    } else {
                        loadOlder.remove();
                        message.className = '';
                        message.textContent = 'All readings in the range are shown';
                    }
                })
                .catch(function (error) {
                    message.textContent = error.message;
                    loadOlder.disabled = false;
                });
        });
    }
})();
