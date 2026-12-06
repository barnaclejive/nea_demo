package com.neademo.api.dataload;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.neademo.api.model.Farm;
import com.neademo.api.model.FarmRepository;
import com.neademo.api.model.Turbine;
import com.neademo.api.model.TurbineRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads farms.csv and turbines.csv. Rows are matched on their code (FARM01,
 * TURB014): existing rows are updated and new ones added, so loading is repeatable
 * and a grown fleet can be loaded over an existing one.
 */
@Component
public class ReferenceDataLoader {

    private static final Logger log = LoggerFactory.getLogger(ReferenceDataLoader.class);

    private final FarmRepository farms;
    private final TurbineRepository turbines;

    public ReferenceDataLoader(FarmRepository farms, TurbineRepository turbines) {
        this.farms = farms;
        this.turbines = turbines;
    }

    public record Result(int farms, int turbines) {
    }

    /** All or nothing: a bad file leaves the database as it was. */
    @Transactional
    public Result load(Path dataDir) {
        Map<String, Farm> farmsByCode = loadFarms(dataDir.resolve("farms.csv"));
        int turbineCount = loadTurbines(dataDir.resolve("turbines.csv"), farmsByCode);
        log.info("Reference data loaded: {} farms, {} turbines", farmsByCode.size(), turbineCount);
        return new Result(farmsByCode.size(), turbineCount);
    }

    private Map<String, Farm> loadFarms(Path file) {
        Map<String, Farm> existing = new HashMap<>();
        farms.findAll().forEach(farm -> existing.put(farm.getCode(), farm));

        Map<String, Farm> loaded = new HashMap<>();
        CsvFile.forEachRow(file, List.of("farm_id", "farm_name", "latitude", "longitude"), row -> {
            Farm farm = existing.computeIfAbsent(row.get("farm_id"), Farm::new);
            farm.update(row.get("farm_name"), new BigDecimal(row.get("latitude")), new BigDecimal(row.get("longitude")));
            loaded.put(farm.getCode(), farms.save(farm));
        });
        return loaded;
    }

    private int loadTurbines(Path file, Map<String, Farm> farmsByCode) {
        Map<String, Turbine> existing = new HashMap<>();
        turbines.findAll().forEach(turbine -> existing.put(turbine.getCode(), turbine));

        int[] count = {0};
        CsvFile.forEachRow(file, List.of("turbine_id", "farm_id", "latitude", "longitude", "rated_power_kw"), row -> {
            Farm farm = farmsByCode.get(row.get("farm_id"));
            if (farm == null) {
                throw new IllegalArgumentException(file.getFileName() + " line " + row.lineNumber()
                        + ": farm '" + row.get("farm_id") + "' is not in farms.csv");
            }
            Turbine turbine = existing.computeIfAbsent(row.get("turbine_id"), Turbine::new);
            turbine.update(farm, new BigDecimal(row.get("latitude")), new BigDecimal(row.get("longitude")),
                    new BigDecimal(row.get("rated_power_kw")));
            turbines.save(turbine);
            count[0]++;
        });
        return count[0];
    }
}
