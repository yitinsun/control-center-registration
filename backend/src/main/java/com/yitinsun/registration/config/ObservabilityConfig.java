package com.yitinsun.registration.config;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component
public class ObservabilityConfig {

    private final Counter registerSuccess;
    private final Counter loginSuccess;
    private final Counter loginFailure;
    private final Counter refreshReuse;

    public ObservabilityConfig(MeterRegistry registry) {
        this.registerSuccess = Counter.builder("auth.register.success").register(registry);
        this.loginSuccess = Counter.builder("auth.login.success").register(registry);
        this.loginFailure = Counter.builder("auth.login.failure").register(registry);
        this.refreshReuse = Counter.builder("auth.refresh.reuse").register(registry);
    }

    public void registerSuccess() {
        registerSuccess.increment();
    }

    public void loginSuccess() {
        loginSuccess.increment();
    }

    public void loginFailure() {
        loginFailure.increment();
    }

    public void refreshReuse() {
        refreshReuse.increment();
    }
}
