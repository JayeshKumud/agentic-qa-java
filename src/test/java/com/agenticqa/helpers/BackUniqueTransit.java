package com.agenticqa.helpers;

import lombok.extern.slf4j.Slf4j;
import com.agenticqa.apis.model.Unique;
import com.agenticqa.context.ScenarioContext;
import lombok.Getter;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A back unique transit: each base name the scenario stored ({@link ScenarioContext#putBaseUnique}) becomes its
 * registration id, other values stay as written; works anywhere on the scenario's thread.
 */
@Slf4j
public class BackUniqueTransit {

    /** @return the transit time, as given */
    @Getter
    private final String time;
    private final List<String> uniqueRegIds;

    /**
     * Fails if no scenario is running on this thread; {@code uniqueIds} is comma-separated, for example "U1, REG-77".
     */
    public BackUniqueTransit(String time, String uniqueIds) {
        this.time = time;
        this.uniqueRegIds = new ArrayList<>();

        if (uniqueIds != null && !uniqueIds.isBlank()) {
            Map<String, Unique> baseUniques = ScenarioContext.current().getBaseUnique();
            if (baseUniques.isEmpty()) {
                log.info("No dynamic unique found");
            }
            for (String unique : uniqueIds.split(",")) {
                String name = unique.trim();                     // trimmed before the lookup, so "U1, U2" finds U2
                if (name.isEmpty()) continue;
                Unique stored = baseUniques.get(name);
                uniqueRegIds.add(stored != null ? stored.getUniqRegId() : name);
            }
            log.info("Back unique transit at {}: {} -> {}", time, uniqueIds, uniqueRegIds);
        } else {
            // no uniques given: add the else branch of the original class here
            log.info("Back unique transit at {}: no uniques given", time);
        }
    }

    /** @return the registration ids, in the order the uniques were given */
    public List<String> getUniqueRegIds() {
        return List.copyOf(uniqueRegIds);
    }
}
