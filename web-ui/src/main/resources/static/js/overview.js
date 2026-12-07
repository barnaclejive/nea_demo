/*
 * Fleet overview (overview.html): the fleet trend chart and the farm map. The summary
 * strip, the ranking and the anomalies table are rendered by the server.
 */
(function () {
    'use strict';

    OutputTrend.draw('fleetTrendChart', 'fleet/series');

    // The same shape per status as the status marks elsewhere, so color is never the only cue.
    var SHAPES = {OK: 'circle', WARNING: 'triangle', CRITICAL: 'rect'};
    var COLORS = {OK: App.colors.ok, WARNING: App.colors.warning, CRITICAL: App.colors.critical};
    var LABELS = {OK: 'OK', WARNING: 'Warning', CRITICAL: 'Critical'};

    /** Marker size in pixels: area grows with the number of turbines. */
    function markerSize(turbineCount) {
        return 10 + 3 * Math.sqrt(turbineCount);
    }

    function degrees(value, positive, negative) {
        return Math.abs(value) + '°' + (value < 0 ? negative : positive);
    }

    /**
     * Labels go to the right of a marker, unless another farm sits close by on that side:
     * then the label goes to the left, so neighbours' names do not run into each other.
     */
    function labelSide(farm, farms) {
        var crowded = farms.some(function (other) {
            var east = other.longitude - farm.longitude;
            return other !== farm && east > 0 && east < 8 && Math.abs(other.latitude - farm.latitude) < 2;
        });
        return crowded ? 'left' : 'right';
    }

    function tooltip(params) {
        var farm = params.data.farm;
        return '<b>' + App.escapeHtml(farm.name) + '</b> <span class="mono">' + App.escapeHtml(farm.code) + '</span><br>'
            + App.statusHtml(farm.status) + '<br>'
            + 'Reporting: ' + farm.reportingTurbines + ' of ' + farm.turbineCount + ' turbines<br>'
            + 'Capacity factor: ' + App.fmt.percent(farm.current.capacityFactor, 1) + '<br>'
            + 'Anomalies in range: ' + App.fmt.number(farm.current.anomalyCount, 0);
    }

    /**
     * A scatter chart on longitude and latitude: no map tiles, so it works offline.
     * Clicking a farm opens its page.
     */
    function drawMap(farms) {
        var located = farms.filter(function (f) { return f.latitude !== null && f.longitude !== null; });
        if (!located.length) {
            App.showMessage('farmMap', 'No farms to show');
            return;
        }
        var options = App.baseChartOptions();
        options.grid = {left: 12, right: 24, top: 20, bottom: 8, containLabel: true};
        options.tooltip.trigger = 'item';
        options.tooltip.formatter = tooltip;
        var axisLabel = options.yAxis.axisLabel;
        options.xAxis = {
            type: 'value', scale: true, boundaryGap: ['18%', '18%'], // room for the labels beside the markers
            axisLine: {show: false}, axisTick: {show: false}, splitLine: options.yAxis.splitLine,
            axisLabel: Object.assign({formatter: function (v) { return degrees(v, 'E', 'W'); }}, axisLabel)
        };
        options.yAxis.scale = true;
        options.yAxis.boundaryGap = ['12%', '12%'];
        options.yAxis.axisLabel = Object.assign({formatter: function (v) { return degrees(v, 'N', 'S'); }}, axisLabel);
        options.series = [{
            type: 'scatter',
            cursor: 'pointer',
            data: located.map(function (farm) {
                var color = COLORS[farm.status] || App.colors.muted;
                return {
                    value: [farm.longitude, farm.latitude],
                    farm: farm,
                    symbol: SHAPES[farm.status] || 'diamond',
                    symbolSize: markerSize(farm.turbineCount),
                    label: {position: labelSide(farm, located)},
                    itemStyle: {color: color, opacity: 0.85, borderColor: App.colors.surface, borderWidth: 1}
                };
            }),
            label: {
                show: true, distance: 6, color: App.colors.text, fontSize: 12,
                formatter: function (params) {
                    var farm = params.data.farm;
                    // The status is spelled out for farms that need attention.
                    return farm.name + (farm.status === 'OK' ? '' : ' · ' + (LABELS[farm.status] || farm.status));
                }
            },
            emphasis: {scale: 1.15}
        }];
        var chart = App.chart('farmMap', options);
        chart.on('click', function (params) {
            if (params.data && params.data.farm) {
                window.location.href = App.pageUrl('/farms/' + encodeURIComponent(params.data.farm.code));
            }
        });
    }

    App.fetchData('farms').then(drawMap).catch(function (error) {
        App.showMessage('farmMap', error.message);
    });
})();
