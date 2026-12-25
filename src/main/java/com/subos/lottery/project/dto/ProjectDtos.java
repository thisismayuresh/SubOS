package com.subos.lottery.project.dto;

import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import com.subos.lottery.project.entity.Project;

public final class ProjectDtos {

    private ProjectDtos() {
    }

    public record CreateProjectRequest(
            @NotBlank @Size(max = 120) String name,
            @Size(min = 2, max = 2) String legalEntityCountry,
            @Size(min = 3, max = 3) String currency
    ) {
    }

    public record UpdateProjectRequest(
            @NotBlank @Pattern(regexp = "[A-Z]{3}", message = "currency must be a 3-letter uppercase ISO code")
            String currency
    ) {
    }

    public record ProjectResponse(
            UUID id,
            String name,
            String legalEntityCountry,
            String currency,
            Instant createdAt,
            Instant updatedAt
    ) {

        public static ProjectResponse from(Project project) {
            return new ProjectResponse(
                    project.getId(),
                    project.getName(),
                    project.getLegalEntityCountry(),
                    project.getCurrency(),
                    project.getCreatedAt(),
                    project.getUpdatedAt()
            );
        }
    }

    public record CreateProjectResponse(ProjectResponse project, String apiKey) {
    }
}
