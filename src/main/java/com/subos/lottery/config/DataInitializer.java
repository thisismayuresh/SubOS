package com.subos.lottery.config;

import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.subos.lottery.auth.entity.AuthToken;
import com.subos.lottery.auth.repository.AuthTokenRepository;
import com.subos.lottery.config.AppProperties.Bootstrap;
import com.subos.lottery.project.entity.Project;
import com.subos.lottery.project.repository.ProjectRepository;

@Component
public class DataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final ProjectRepository projectRepository;
    private final AuthTokenRepository authTokenRepository;
    private final AppProperties appProperties;

    public DataInitializer(
            ProjectRepository projectRepository,
            AuthTokenRepository authTokenRepository,
            AppProperties appProperties
    ) {
        this.projectRepository = projectRepository;
        this.authTokenRepository = authTokenRepository;
        this.appProperties = appProperties;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Bootstrap bootstrap = appProperties.bootstrap();
        String projectName = bootstrap != null && StringUtils.hasText(bootstrap.defaultProjectName())
                ? bootstrap.defaultProjectName().trim()
                : "default";
        String currency = bootstrap != null && StringUtils.hasText(bootstrap.defaultProjectCurrency())
                ? normalizeCurrency(bootstrap.defaultProjectCurrency())
                : "USD";
        String apiKey = bootstrap != null && StringUtils.hasText(bootstrap.defaultApiKey())
                ? bootstrap.defaultApiKey().trim()
                : "subos-local-api-key";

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
