/*
 * Anomalies page: "Load more" appends the next page of events to the table instead of
 * replacing the page. The first page is rendered by the server (anomalies.html), and the
 * button is a real link, so the page also works without this script.
 */
(function () {
    'use strict';

    var PAGE_SIZE = 50;
    var TYPE_LABELS = {
        GEARBOX_OVERHEAT: 'Gearbox overheating',
        ZERO_OUTPUT_IN_WIND: 'Zero output in wind',
        PITCH_SPIKE: 'Blade pitch spike'
    };

    var button = document.getElementById('loadMore');
    if (!button) {
        return; // everything is already shown
    }
    var rows = document.getElementById('anomalyRows');
    var shownCount = document.getElementById('shownCount');
    var message = document.getElementById('loadMessage');

    function cell(html, className) {
        return '<td' + (className ? ' class="' + className + '"' : '') + '>' + html + '</td>';
    }

    /** The same row as templates/anomaly-rows.html. */
    function rowHtml(a) {
        var esc = App.escapeHtml;
        var unit = a.peakValue === null || !a.peakUnit ? '' : (a.peakUnit === '°' ? '°' : ' ' + a.peakUnit);
        return '<tr>'
            + cell(App.severityHtml(a.severity))
            + cell(esc(TYPE_LABELS[a.type] || a.type))
            + cell('<a class="mono" href="' + esc(App.pageUrl('/turbines/' + encodeURIComponent(a.turbineCode))) + '">'
                + esc(a.turbineCode) + '</a>')
            + cell('<a href="' + esc(App.pageUrl('/farms/' + encodeURIComponent(a.farmCode))) + '">' + esc(a.farmName) + '</a>')
            + cell(App.fmt.dateTime(a.startedAt), 'mono')
            + cell(a.durationMinutes === null ? App.fmt.NO_VALUE : a.durationMinutes + ' min', 'num')
            + cell(App.fmt.number(a.peakValue, 1) + esc(unit), 'num')
            + cell(esc(a.description))
            + '</tr>';
    }

    button.addEventListener('click', function (event) {
        event.preventDefault();
        if (button.classList.contains('disabled')) {
            return;
        }
        button.classList.add('disabled');
        message.textContent = '';
        var data = button.dataset;
        App.fetchData('anomalies', {
            farm: data.farm, turbine: data.turbine, type: data.type, severity: data.severity,
            cursor: data.cursor, limit: PAGE_SIZE
        }).then(function (page) {
            rows.insertAdjacentHTML('beforeend', page.items.map(rowHtml).join(''));
            shownCount.textContent = Number(shownCount.textContent) + page.items.length;
            if (page.nextCursor) {
                data.cursor = page.nextCursor;
                button.classList.remove('disabled');
            } else {
                button.remove();
            }
        }).catch(function (error) {
            message.textContent = error.message;
            button.classList.remove('disabled');
        });
    });
})();
