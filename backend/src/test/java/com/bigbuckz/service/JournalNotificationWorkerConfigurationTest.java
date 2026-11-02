package com.bigbuckz.service;

import com.bigbuckz.repository.JournalNotificationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class JournalNotificationWorkerConfigurationTest {
    ApplicationContextRunner runner = new ApplicationContextRunner()
        .withBean(JournalNotificationRepository.class,() -> mock(JournalNotificationRepository.class))
        .withBean(JournalNotificationProcessor.class,() -> mock(JournalNotificationProcessor.class))
        .withUserConfiguration(JournalNotificationWorker.class);

    @Test void workerDisabledByDefault() {
        runner.run(context -> assertThat(context).doesNotHaveBean(JournalNotificationWorker.class));
    }
    @Test void explicitEnableCreatesWorker() {
        runner.withPropertyValues("app.journal-notifications.enabled=true")
            .run(context -> assertThat(context).hasSingleBean(JournalNotificationWorker.class));
    }
}
