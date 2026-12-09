package com.agenticqa.api;


import lombok.extern.slf4j.Slf4j;
import java.lang.reflect.InvocationTargetException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Creates each API class once for the whole run: {@code ApiFactory.getApi(CustomerApi.class).postCustomer(body)}.
 * Safe to share, because an {@link Api} holds only final settings.
 */
@Slf4j
public class ApiFactory {
    private ApiFactory() {}

    static private final List<Api> createdApis = new CopyOnWriteArrayList<>();

    /** The shared instance of an API class, created on first use with its no-argument constructor. */
    public static <T extends Api> T getApi(Class<T> apiToCreate) {
        for (Api api : createdApis) {
            if (api.getClass().equals(apiToCreate)) {
                return apiToCreate.cast(api);
            }
        }

        T apiInstance;

        try {

            apiInstance = apiToCreate.getDeclaredConstructor().newInstance();
            createdApis.add(apiInstance);
            log.info("Created api instance: {}", apiToCreate.getSimpleName());

        } catch (InstantiationException | IllegalAccessException | IllegalArgumentException | InvocationTargetException
                 | NoSuchMethodException | SecurityException e) {
            throw new RuntimeException("Unable to create api instance: " + apiToCreate.getName(), e);
        }

        return apiInstance;
    }
}
