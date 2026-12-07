/*
 * The fleet tree (fragments/fleettree.html): scrolls the current turbine into view
 * and filters farms and turbines as the user types.
 */
(function () {
    'use strict';


    var tree = document.getElementById('fleetTree');
    var current = tree.querySelector('.tree-turbine.current');
    if (current && window.matchMedia('(max-width: 991px)').matches) {
        tree.open = false; // above a turbine's charts on a narrow screen: start collapsed
    }
    if (current) {
        // Bring the current turbine into view inside the tree without scrolling the page.
        var body = tree.querySelector('.tree-body');
        body.scrollTop = Math.max(0, current.offsetTop - body.offsetTop - body.clientHeight / 2);
    }

    document.getElementById('treeFilter').addEventListener('input', function (event) {
        var text = event.target.value.trim().toLowerCase();
        var anyShown = false;
        tree.querySelectorAll('.tree-farm').forEach(function (farm) {
            var farmMatches = farm.dataset.name.indexOf(text) >= 0;
            var turbineShown = false;
            farm.querySelectorAll('li[data-name]').forEach(function (item) {
                var show = farmMatches || item.dataset.name.indexOf(text) >= 0;
                item.hidden = !show;
                turbineShown = turbineShown || show;
            });
            farm.hidden = !turbineShown;
            if (text) {
                farm.open = turbineShown && !farmMatches; // open the farms that hold a matching turbine
            }
            anyShown = anyShown || turbineShown;
        });
        document.getElementById('treeNoMatch').hidden = anyShown;
    });
})();
