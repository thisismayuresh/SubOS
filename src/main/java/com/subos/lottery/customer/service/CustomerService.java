package com.subos.lottery.customer.service;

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

import com.subos.lottery.checkout.service.PlanPurchaseService;
import com.subos.lottery.common.api.OffsetPageRequest;
import com.subos.lottery.common.api.PageResponse;
import com.subos.lottery.common.exception.ConflictException;
import com.subos.lottery.common.exception.ResourceNotFoundException;
import com.subos.lottery.common.exception.ValidationException;
import com.subos.lottery.customer.dto.CustomerDtos.CreateCustomerRequest;
import com.subos.lottery.customer.dto.CustomerDtos.CustomerResponse;
import com.subos.lottery.customer.dto.CustomerDtos.UpdateCustomerRequest;
import com.subos.lottery.membership.repository.MembershipRepository;
import com.subos.lottery.plans.entity.Plan;
import com.subos.lottery.plans.repository.PlanRepository;
import com.subos.lottery.referral.service.ReferralService;
import com.subos.lottery.wallet.dto.WalletDtos.WalletBalanceResponse;
import com.subos.lottery.wallet.service.WalletService;

import jakarta.persistence.criteria.Predicate;
import com.subos.lottery.customer.entity.Customer;
import com.subos.lottery.customer.repository.CustomerRepository;

@Service
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final WalletService walletService;
    private final ReferralService referralService;
    private final ReferralCodeGenerator referralCodeGenerator;
    private final PlanRepository planRepository;
    private final PlanPurchaseService planPurchaseService;
    private final MembershipRepository membershipRepository;

    public CustomerService(
            CustomerRepository customerRepository,
            WalletService walletService,
            ReferralService referralService,
            ReferralCodeGenerator referralCodeGenerator,
            PlanRepository planRepository,
            PlanPurchaseService planPurchaseService,
            MembershipRepository membershipRepository
    ) {
        this.customerRepository = customerRepository;
        this.walletService = walletService;
        this.referralService = referralService;
        this.referralCodeGenerator = referralCodeGenerator;
        this.planRepository = planRepository;
        this.planPurchaseService = planPurchaseService;
        this.membershipRepository = membershipRepository;
    }

    @Transactional
    public CustomerResponse create(UUID projectId, CreateCustomerRequest request) {
        String externalId = requireText(request.externalId(), "externalId");
        if (customerRepository.existsByProjectIdAndExternalId(projectId, externalId)) {
            throw new ConflictException("Customer externalId already exists: " + externalId);
        }
        String email = normalizeEmail(request.email());
        if (customerRepository.existsByProjectIdAndEmail(projectId, email)) {
            throw new ConflictException("Customer email already exists: " + email);
        }
        String name = requireText(request.name(), "name");

        String requestedPlanCode = trimToNull(request.planCode());
        Plan requestedPlan = null;
        if (requestedPlanCode != null) {
            requestedPlan = planRepository.findDetailedByProjectIdAndCode(projectId, requestedPlanCode)
                    .orElseThrow(() -> new ResourceNotFoundException("Plan not found: " + requestedPlanCode));
            if (requestedPlan.getFixedCost().compareTo(BigDecimal.ZERO) > 0) {
                throw new ValidationException(
                        "Customers cannot be auto-enrolled in a paid plan at creation. "
                                + "Create the customer and then purchase the plan through the wallet."
                );
            }
        }

        Customer customer = new Customer();
        customer.setProjectId(projectId);
        customer.setExternalId(externalId);
        customer.setName(name);
        customer.setEmail(email);
        customer.setAddress(trimToNull(request.address()));
        customer.setReferralCode(generateUniqueReferralCode(projectId));
        Customer savedCustomer = customerRepository.save(customer);

        walletService.createAccount(projectId, savedCustomer.getId());

        if (StringUtils.hasText(request.referralCode())) {
            referralService.applyReferral(projectId, savedCustomer.getId(), request.referralCode());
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
                    savedCustomer.getExternalId(),
                    planCodeToActivate,
                    null,
                    "customer-create:" + savedCustomer.getId() + ":plan"
            );
        }

        WalletBalanceResponse wallet = walletService.getBalance(projectId, savedCustomer.getId());
        return CustomerResponse.from(savedCustomer, wallet.availableUnits(), wallet.heldUnits());
    }

    @Transactional(readOnly = true)
    public PageResponse<CustomerResponse> list(UUID projectId, String search, int offset, int limit) {
        Specification<Customer> specification = (root, query, criteriaBuilder) -> {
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
        Page<Customer> page = customerRepository.findAll(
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
    public CustomerResponse get(UUID projectId, String externalId) {
        return toResponse(requireCustomer(projectId, externalId));
    }

    @Transactional
    public CustomerResponse update(UUID projectId, String externalId, UpdateCustomerRequest request) {
        if (request.name() == null && request.email() == null && request.address() == null) {
            throw new ValidationException("At least one of name, email or address must be provided.");
        }
        Customer customer = customerRepository.findByProjectIdAndExternalIdForUpdate(projectId, externalId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + externalId));

        if (request.email() != null) {
            String email = normalizeEmail(request.email());
            if (customerRepository.existsByProjectIdAndEmailAndIdNot(projectId, email, customer.getId())) {
                throw new ConflictException("Customer email already exists: " + email);
            }
            customer.setEmail(email);
        }
        if (request.name() != null) {
            customer.setName(requireText(request.name(), "name"));
        }
        if (request.address() != null) {
            customer.setAddress(trimToNull(request.address()));
        }
        Customer saved = customerRepository.save(customer);
        return toResponse(saved);
    }

    @Transactional
    public void delete(UUID projectId, String externalId) {
        Customer customer = customerRepository.findByProjectIdAndExternalIdForUpdate(projectId, externalId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + externalId));
        if (membershipRepository.existsByProjectIdAndCustomerIdAndActiveTrue(projectId, customer.getId())) {
            throw new ConflictException("Cannot delete a customer with an active membership.");
        }
        WalletBalanceResponse wallet = walletService.getBalanceOrZero(projectId, customer.getId());
        if (wallet.totalUnits().compareTo(BigDecimal.ZERO) != 0) {
            throw new ConflictException("Cannot delete a customer with a non-zero wallet balance.");
        }
        customerRepository.delete(customer);
    }

    public Customer requireCustomer(UUID projectId, String externalId) {
        return customerRepository.findByProjectIdAndExternalId(projectId, externalId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + externalId));
    }

    private CustomerResponse toResponse(Customer customer) {
        WalletBalanceResponse wallet = walletService.getBalanceOrZero(
                customer.getProjectId(),
                customer.getId()
        );
        return CustomerResponse.from(customer, wallet.availableUnits(), wallet.heldUnits());
    }

    private String generateUniqueReferralCode(UUID projectId) {
        for (int attempt = 0; attempt < 20; attempt++) {
            String code = referralCodeGenerator.generateCode();
            if (!customerRepository.existsByProjectIdAndReferralCode(projectId, code)) {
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
