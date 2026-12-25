package com.subos.lottery.project.service;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.subos.lottery.auth.entity.AuthToken;
import com.subos.lottery.auth.service.AuthTokenService;
import com.subos.lottery.common.exception.ConflictException;
import com.subos.lottery.common.exception.ResourceNotFoundException;
import com.subos.lottery.project.dto.ProjectDtos.CreateProjectRequest;
import com.subos.lottery.project.dto.ProjectDtos.CreateProjectResponse;
import com.subos.lottery.project.dto.ProjectDtos.ProjectResponse;
import com.subos.lottery.project.dto.ProjectDtos.UpdateProjectRequest;
import com.subos.lottery.project.entity.Project;
import com.subos.lottery.project.repository.ProjectRepository;

@Service
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final AuthTokenService authTokenService;

    public ProjectService(ProjectRepository projectRepository, AuthTokenService authTokenService) {
        this.projectRepository = projectRepository;
        this.authTokenService = authTokenService;
    }

    @Transactional(readOnly = true)
    public List<ProjectResponse> listProjects() {
        return projectRepository.findAll()
                .stream()
                .map(ProjectResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public ProjectResponse getProject(String projectIdOrName) {
        return ProjectResponse.from(resolveProject(projectIdOrName));
    }

    @Transactional
    public CreateProjectResponse createProject(CreateProjectRequest request) {
        String normalizedName = request.name().trim();
        if (projectRepository.existsByName(normalizedName)) {
            throw new ConflictException("Project name already exists: " + normalizedName);
        }

        Project project = new Project();
        project.setName(normalizedName);
        project.setLegalEntityCountry(resolveCountry(request.legalEntityCountry()));
        project.setCurrency(resolveCurrency(request.currency()));
        Project savedProject = projectRepository.save(project);

        AuthToken authToken = authTokenService.createGeneratedToken(savedProject.getId());
        return new CreateProjectResponse(ProjectResponse.from(savedProject), authToken.getTokenValue());
    }

    @Transactional
    public ProjectResponse updateProject(UUID projectId, UpdateProjectRequest request) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
        project.setCurrency(request.currency().toUpperCase(Locale.ROOT));
        return ProjectResponse.from(projectRepository.save(project));
    }

    @Transactional(readOnly = true)
    public Project requireProject(UUID projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
    }

    @Transactional(readOnly = true)
    public Project findDefaultProject() {
        return projectRepository.findByName("default")
                .orElseThrow(() -> new ResourceNotFoundException("Default project is not configured."));
    }

    private Project resolveProject(String projectIdOrName) {
        try {
            UUID projectId = UUID.fromString(projectIdOrName);
            return projectRepository.findById(projectId)
                    .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
        } catch (IllegalArgumentException ignored) {
            return projectRepository.findByName(projectIdOrName)
                    .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectIdOrName));
        }
    }

    private String resolveCountry(String legalEntityCountry) {
        if (!StringUtils.hasText(legalEntityCountry)) {
            return "US";
        }
        return legalEntityCountry.toUpperCase(Locale.ROOT);
    }

    private String resolveCurrency(String currency) {
        if (!StringUtils.hasText(currency)) {
            return "USD";
        }
        return currency.toUpperCase(Locale.ROOT);
    }
}
