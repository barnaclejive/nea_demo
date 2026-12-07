/*
 * Farm comparison (farms.html): click a column heading to sort the table by it; click
 * again to reverse. Headings opt in with data-sort="number" or "text", and each cell
 * gives its raw value in data-value. Rows without a value always go last.
 * A click or key press on a heading's help marker ("i") explains the column; it does not sort.
 */
(function () {
    'use strict';

    var table = document.getElementById('farmsTable');
    if (!table) {
        return;
    }
    var headings = Array.prototype.slice.call(table.querySelectorAll('thead th'));
    var body = table.tBodies[0];

    function sortBy(heading) {
        var column = headings.indexOf(heading);
        var numeric = heading.dataset.sort === 'number';
        // First click: numbers largest first, text A to Z. A second click reverses.
        var current = heading.getAttribute('aria-sort');
        var ascending = current ? current === 'descending' : !numeric;

        function value(row) {
            var raw = row.cells[column].dataset.value;
            if (raw === undefined || raw === '') return null;
            return numeric ? Number(raw) : raw.toLowerCase();
        }

        var rows = Array.prototype.slice.call(body.rows).filter(function (row) {
            return row.cells.length === headings.length; // skips the "no farms" row
        });
        rows.sort(function (a, b) {
            var x = value(a), y = value(b);
            if (x === null || y === null) return (x === null) - (y === null);
            var order = numeric ? x - y : x.localeCompare(y);
            return ascending ? order : -order;
        });
        rows.forEach(function (row) { body.appendChild(row); });

        headings.forEach(function (h) { h.removeAttribute('aria-sort'); });
        heading.setAttribute('aria-sort', ascending ? 'ascending' : 'descending');
    }

    headings.forEach(function (heading) {
        if (!heading.dataset.sort) {
            return;
        }
        heading.tabIndex = 0;
        heading.addEventListener('click', function (event) {
            if (!event.target.closest('.help')) {
                sortBy(heading);
            }
        });
        heading.addEventListener('keydown', function (event) {
            if ((event.key === 'Enter' || event.key === ' ') && !event.target.closest('.help')) {
                event.preventDefault();
                sortBy(heading);
            }
        });
    });
})();
