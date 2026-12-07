/*
 * The "output vs expected" trend chart, shared by the fleet overview and the farm page.
 *
 *   OutputTrend.draw('fleetTrendChart', 'fleet/series');
 *   OutputTrend.draw('farmTrendChart', 'farms/FARM01/series');
 *
 * Both endpoints answer in the same shape. If the page has an element whose id is the
 * chart's id + 'Note', it is filled with the resolution of the data ("hourly averages").
 */
var OutputTrend = (function () {
    'use strict';

    var MAX_POINTS = 300;

    function megawatts(kw) {
        return kw === null || kw === undefined ? null : kw / 1000;
    }

    /**
     * Chart rows [time, actual MW, expected MW, completeness] from the API's points. The
     * API leaves out buckets without data; a row of nulls is put in each such hole so the
     * line breaks there instead of bridging the missing data.
     */
    function rows(series) {
        var stepMs = series.bucketSeconds * 1000;
        var result = [];
        var previous = null;
        series.points.forEach(function (p) {
            var t = Date.parse(p.t);
            if (previous !== null && t - previous > stepMs) {
                result.push([previous + stepMs, null, null, null]);
            }
            result.push([t, megawatts(p.avgPowerKw), megawatts(p.expectedPowerKw), p.completeness]);
            previous = t;
        });
        return result;
    }

    function resolutionText(series) {
        var hours = series.bucketSeconds / 3600;
        if (hours === 1) return 'Hourly averages';
        if (hours === 24) return 'Daily averages';
        return hours < 24 ? hours + '-hour averages' : (hours / 24) + '-day averages';
    }

    function tooltip(params) {
        var row = params[0].data;
        return '<div class="mono">' + App.fmt.dateTime(row[0]) + ' UTC</div>'
            + 'Actual: <b>' + App.fmt.number(row[1], 1) + ' MW</b><br>'
            + 'Expected: ' + App.fmt.number(row[2], 1) + ' MW<br>'
            + 'Completeness: ' + App.fmt.percent(row[3], 1);
    }

    function draw(chartId, path) {
        App.fetchData(path, {maxPoints: MAX_POINTS}).then(function (series) {
            if (!series.points.length) {
                App.showMessage(chartId, 'No readings in this range');
                return;
            }
            var data = rows(series);
            var options = App.baseChartOptions();
            options.yAxis.name = 'MW';
            options.yAxis.scale = true; // output rarely nears zero; do not flatten the line
            options.tooltip.formatter = tooltip;
            options.dataset = {source: data};
            options.series = [
                {name: 'Actual', type: 'line', showSymbol: data.length < 3, encode: {x: 0, y: 1},
                    lineStyle: {width: 1.5}},
                {name: 'Expected', type: 'line', showSymbol: false, encode: {x: 0, y: 2},
                    color: App.colors.muted, lineStyle: {type: 'dashed', width: 1.5}}
            ];
            App.chart(chartId, options);

            var note = document.getElementById(chartId + 'Note');
            if (note) {
                note.textContent = resolutionText(series);
            }
        }).catch(function (error) {
            App.showMessage(chartId, error.message);
        });
    }

    return {draw: draw};
})();
