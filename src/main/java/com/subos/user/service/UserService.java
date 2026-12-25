package com.subos.user.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.subos.checkout.service.PlanPurchaseService;
import com.subos.common.api.OffsetPageRequest;
import com.subos.common.api.PageResponse;
import com.subos.common.exception.ConflictException;
import com.subos.common.exception.ResourceNotFoundException;
import com.subos.common.exception.ValidationException;
import com.subos.user.dto.UserDtos.CreateUserRequest;
import com.subos.user.dto.UserDtos.UserResponse;
import com.subos.user.dto.UserDtos.UpdateUserRequest;
import com.subos.membership.repository.MembershipRepository;
import com.subos.entity.Plan;
import com.subos.plans.repository.PlanRepository;
import com.subos.referral.service.ReferralService;
import com.subos.wallet.dto.WalletDtos.WalletBalanceResponse;
import com.subos.wallet.service.WalletService;

import jakarta.persistence.criteria.Predicate;
import com.subos.entity.User;
import com.subos.user.repository.UserRepository;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final WalletService walletService;
    private final ReferralService referralService;
    private final ReferralCodeGenerator referralCodeGenerator;
    private final PlanRepository planRepository;
    private final PlanPurchaseService planPurchaseService;
    private final MembershipRepository membershipRepository;

    public UserService(
            UserRepository userRepository,
            WalletService walletService,
            ReferralService referralService,
            ReferralCodeGenerator referralCodeGenerator,
            PlanRepository planRepository,
            PlanPurchaseService planPurchaseService,
            MembershipRepository membershipRepository
    ) {
        this.userRepository = userRepository;
        this.walletService = walletService;
        this.referralService = referralService;
        this.referralCodeGenerator = referralCodeGenerator;
        this.planRepository = planRepository;
        this.planPurchaseService = planPurchaseService;
        this.membershipRepository = membershipRepository;
    }

    @Transactional
    public UserResponse create(UUID projectId, CreateUserRequest request) {
        String externalId = requireText(request.externalId(), "externalId");
        if (userRepository.existsByProjectIdAndExternalId(projectId, externalId)) {
            throw new ConflictException("User externalId already exists: " + externalId);
        }
        String email = normalizeEmail(request.email());
        if (userRepository.existsByProjectIdAndEmail(projectId, email)) {
            throw new ConflictException("User email already exists: " + email);
        }
        String name = requireText(request.name(), "name");

        String requestedPlanCode = trimToNull(request.planCode());
        Plan requestedPlan = null;
        if (requestedPlanCode != null) {
            requestedPlan = planRepository.findDetailedByProjectIdAndCode(projectId, requestedPlanCode)
                    .orElseThrow(() -> new ResourceNotFoundException("Plan not found: " + requestedPlanCode));
            if (requestedPlan.getFixedCost().compareTo(BigDecimal.ZERO) > 0) {
                throw new ValidationException(
                        "Users cannot be auto-enrolled in a paid plan at creation. "
                                + "Create the user and then purchase the plan through the wallet."
                );
            }
        }

        User user = new User();
        user.setProjectId(projectId);
        user.setExternalId(externalId);
        user.setName(name);
        user.setEmail(email);
        user.setAddress(trimToNull(request.address()));
        user.setReferralCode(generateUniqueReferralCode(projectId));
        User savedUser = userRepository.save(user);

        walletService.createAccount(projectId, savedUser.getId());

        if (StringUtils.hasText(request.referralCode())) {
            referralService.applyReferral(projectId, savedUser.getId(), request.referralCode());
        }

        String planCodeToActivate = null;
        if (requestedPlan != null) {
            planCodeToActivate = requestedPlan.getCode();
        } else {
            Plan defaultPlan = planRepository.findDefaultDetailed(projectId).orElse(null);
            if (defaultPlan != null && defaultPlan.getFixedCost().compareTo(BigDecimal.ZERO) == 0) {
                planCodeToActivate = defaultPlan.getCode();
            }
        }
        if (planCodeToActivate != null) {
            planPurchaseService.purchase(
                    projectId,
                    savedUser.getExternalId(),
                    planCodeToActivate,
                    null,
                    "user-create:" + savedUser.getId() + ":plan"
            );
        }

        WalletBalanceResponse wallet = walletService.getBalance(projectId, savedUser.getId());
        return UserResponse.from(savedUser, wallet.availableUnits(), wallet.heldUnits());
    }

    @Transactional(readOnly = true)
    public PageResponse<UserResponse> list(UUID projectId, String search, int offset, int limit) {
        Specification<User> specification = (root, query, criteriaBuilder) -> {
            Predicate predicate = criteriaBuilder.equal(root.get("projectId"), projectId);
            if (StringUtils.hasText(search)) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                Predicate nameMatch = criteriaBuilder.like(criteriaBuilder.lower(root.get("name")), pattern);
                Predicate emailMatch = criteriaBuilder.like(criteriaBuilder.lower(root.get("email")), pattern);
                Predicate externalMatch = criteriaBuilder.like(criteriaBuilder.lower(root.get("externalId")), pattern);
                predicate = criteriaBuilder.and(
                        predicate,
                        criteriaBuilder.or(nameMatch, emailMatch, externalMatch)
                );
            }
            return predicate;
        };
        Page<User> page = userRepository.findAll(
                specification,
                OffsetPageRequest.of(offset, limit, Sort.by(Sort.Direction.DESC, "createdAt"))
        );
        return PageResponse.of(
                page.getContent().stream().map(this::toResponse).toList(),
                page.getTotalElements(),
                limit,
                offset
        );
    }

    @Transactional(readOnly = true)
    public UserResponse get(UUID projectId, String externalId) {
        return toResponse(userRepository.getByProjectIdAndExternalId(projectId, externalId));
    }

    @Transactional
    public UserResponse update(UUID projectId, String externalId, UpdateUserRequest request) {
        if (request.name() == null && request.email() == null && request.address() == null) {
            throw new ValidationException("At least one of name, email or address must be provided.");
        }
        User user = userRepository.getByProjectIdAndExternalIdForUpdate(projectId, externalId);

        if (request.email() != null) {
            String email = normalizeEmail(request.email());
            if (userRepository.existsByProjectIdAndEmailAndIdNot(projectId, email, user.getId())) {
                throw new ConflictException("User email already exists: " + email);
            }
            user.setEmail(email);
        }
        if (request.name() != null) {
            user.setName(requireText(request.name(), "name"));
        }
        if (request.address() != null) {
            user.setAddress(trimToNull(request.address()));
        }
        User saved = userRepository.save(user);
        return toResponse(saved);
    }

    @Transactional
    public void delete(UUID projectId, String externalId) {
        User user = userRepository.getByProjectIdAndExternalIdForUpdate(projectId, externalId);
        if (membershipRepository.existsByProjectIdAndUserIdAndActiveTrue(projectId, user.getId())) {
            throw new ConflictException("Cannot delete a user with an active membership.");
        }
        WalletBalanceResponse wallet = walletService.getBalanceOrZero(projectId, user.getId());
        if (wallet.totalUnits().compareTo(BigDecimal.ZERO) != 0) {
            throw new ConflictException("Cannot delete a user with a non-zero wallet balance.");
        }
        userRepository.delete(user);
    }

    private UserResponse toResponse(User user) {
        WalletBalanceResponse wallet = walletService.getBalanceOrZero(
                user.getProjectId(),
                user.getId()
        );
        return UserResponse.from(user, wallet.availableUnits(), wallet.heldUnits());
    }

    private String generateUniqueReferralCode(UUID projectId) {
        for (int attempt = 0; attempt < 20; attempt++) {
            String code = referralCodeGenerator.generateCode();
            if (!userRepository.existsByProjectIdAndReferralCode(projectId, code)) {
                return code;
            }
        }
        throw new IllegalStateException("Unable to generate a unique referral code.");
    }

    private String normalizeEmail(String rawEmail) {
        if (!StringUtils.hasText(rawEmail)) {
            throw new ValidationException("Email is required.");
        }
        return rawEmail.trim().toLowerCase(Locale.ROOT);
    }

    private String requireText(String value, String field) {
        if (!StringUtils.hasText(value)) {
            throw new ValidationException(field + " must not be blank.");
        }
        return value.trim();
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
