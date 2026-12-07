/* Farm page (farm.html): the farm's output trend. The turbine table is rendered by the server. */
(function () {
    'use strict';

    var farmCode = document.querySelector('main').dataset.farmCode;
    OutputTrend.draw('farmTrendChart', 'farms/' + encodeURIComponent(farmCode) + '/series');
})();
