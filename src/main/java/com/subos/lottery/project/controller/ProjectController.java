package com.subos.lottery.project.controller;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.subos.lottery.common.api.ApiPaths;
import com.subos.lottery.common.exception.ForbiddenException;
import com.subos.lottery.common.security.ApiPrincipal;
import com.subos.lottery.project.dto.ProjectDtos.CreateProjectRequest;
import com.subos.lottery.project.dto.ProjectDtos.CreateProjectResponse;
import com.subos.lottery.project.dto.ProjectDtos.ProjectResponse;
import com.subos.lottery.project.dto.ProjectDtos.UpdateProjectRequest;

import jakarta.validation.Valid;
import com.subos.lottery.project.service.ProjectService;

@RestController
@RequestMapping(ApiPaths.V1 + "/projects")
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    @GetMapping
    public List<ProjectResponse> listProjects() {
        return projectService.listProjects();
    }

    @GetMapping("/{projectIdOrName}")
    public ProjectResponse getProject(@PathVariable String projectIdOrName) {
        return projectService.getProject(projectIdOrName);
    }

    @PostMapping
    public ResponseEntity<CreateProjectResponse> createProject(
            @Valid @RequestBody CreateProjectRequest request
    ) {
        CreateProjectResponse response = projectService.createProject(request);
        URI location = URI.create(ApiPaths.V1 + "/projects/" + response.project().id());
        return ResponseEntity.created(location).body(response);
    }

    @PutMapping("/{projectId}")
    public ProjectResponse updateProject(
            @PathVariable UUID projectId,
            @AuthenticationPrincipal ApiPrincipal principal,
            @Valid @RequestBody UpdateProjectRequest request
    ) {
        if (!principal.projectId().equals(projectId)) {
            throw new ForbiddenException("You can only update your own project.");
        }
        return projectService.updateProject(projectId, request);
    }
}
