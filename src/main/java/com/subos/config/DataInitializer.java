package com.subos.config;

import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.subos.entity.AuthToken;
import com.subos.auth.repository.AuthTokenRepository;
import com.subos.entity.Project;
import com.subos.project.repository.ProjectRepository;
import com.subos.settings.service.AppSettingsService;
import com.subos.settings.service.AppSettingsService.BootstrapSettings;

@Component
public class DataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final ProjectRepository projectRepository;
    private final AuthTokenRepository authTokenRepository;
    private final AppSettingsService appSettingsService;

    public DataInitializer(
            ProjectRepository projectRepository,
            AuthTokenRepository authTokenRepository,
            AppSettingsService appSettingsService
    ) {
        this.projectRepository = projectRepository;
        this.authTokenRepository = authTokenRepository;
        this.appSettingsService = appSettingsService;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        BootstrapSettings bootstrap = appSettingsService.bootstrap();
        String projectName = bootstrap.defaultProjectName();
        String currency = normalizeCurrency(bootstrap.defaultProjectCurrency());
        String apiKey = bootstrap.defaultApiKey();

        Project project = projectRepository.findByName(projectName).orElseGet(() -> {
            Project created = new Project();
            created.setName(projectName);
            created.setCurrency(currency);
            created.setLegalEntityCountry("US");
            Project saved = projectRepository.save(created);
            log.info("Bootstrapped default project '{}' with currency {}.", saved.getName(), saved.getCurrency());
            return saved;
        });

        if (authTokenRepository.findByProjectId(project.getId()).isEmpty()) {
            if (authTokenRepository.existsByTokenValue(apiKey)) {
                log.warn(
                        "Bootstrap API key is already assigned to another project; skipping default token creation for project '{}'.",
                        project.getName()
                );
                return;
            }
            AuthToken token = new AuthToken();
            token.setProjectId(project.getId());
            token.setName("default");
            token.setTokenValue(apiKey);
            authTokenRepository.save(token);
            log.info("Bootstrapped default API token for project '{}'.", project.getName());
        }
    }

    private String normalizeCurrency(String rawCurrency) {
        String currency = rawCurrency.trim().toUpperCase(Locale.ROOT);
        if (currency.length() != 3) {
            throw new IllegalStateException("Bootstrap default project currency must be a 3-letter code.");
        }
        return currency;
    }
}
