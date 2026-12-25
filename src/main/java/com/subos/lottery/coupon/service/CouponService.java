package com.subos.lottery.coupon.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.subos.lottery.common.api.OffsetPageRequest;
import com.subos.lottery.common.api.PageResponse;
import com.subos.lottery.common.exception.ConflictException;
import com.subos.lottery.common.exception.ResourceNotFoundException;
import com.subos.lottery.common.exception.ValidationException;
import com.subos.lottery.common.util.MoneyUtils;
import com.subos.lottery.coupon.dto.CouponDtos.CouponResponse;
import com.subos.lottery.coupon.dto.CouponDtos.CouponStatusRequest;
import com.subos.lottery.coupon.dto.CouponDtos.CreateCouponRequest;
import com.subos.lottery.coupon.dto.CouponDtos.UpdateCouponRequest;

import jakarta.persistence.criteria.Predicate;
import com.subos.lottery.coupon.entity.Coupon;
import com.subos.lottery.coupon.entity.CouponRedemption;
import com.subos.lottery.coupon.enums.CouponType;
import com.subos.lottery.coupon.repository.CouponRedemptionRepository;
import com.subos.lottery.coupon.repository.CouponRepository;

@Service
public class CouponService {

    private static final Pattern CODE_PATTERN = Pattern.compile("[A-Z0-9][A-Z0-9_-]{2,79}");

    private final CouponRepository couponRepository;
    private final CouponRedemptionRepository redemptionRepository;
    private final Clock clock;

    public CouponService(
            CouponRepository couponRepository,
            CouponRedemptionRepository redemptionRepository,
            Clock clock
    ) {
        this.couponRepository = couponRepository;
        this.redemptionRepository = redemptionRepository;
        this.clock = clock;
    }

    @Transactional
    public CouponResponse create(UUID projectId, CreateCouponRequest request) {
        String code = normalizeCode(request.code());
        if (couponRepository.existsByProjectIdAndCodeAndDeletedAtIsNull(projectId, code)) {
            throw new ConflictException("Coupon code already exists: " + code);
        }
        validateCouponValues(
                request.type(),
                request.unit(),
                request.maxRedemptions(),
                request.startDate(),
                request.expiryDate()
        );

        Coupon coupon = new Coupon();
        coupon.setProjectId(projectId);
        coupon.setCode(code);
        coupon.setName(requireName(request.name()));
        coupon.setType(request.type());
        coupon.setUnit(MoneyUtils.scale(request.unit()));
        coupon.setMaxRedemptions(request.maxRedemptions());
        coupon.setStartDate(request.startDate());
        coupon.setExpiryDate(request.expiryDate());
        coupon.setCurrency(normalizeCurrency(request.currency()));
        coupon.setActive(true);
        return toResponse(couponRepository.save(coupon));
    }

    @Transactional(readOnly = true)
    public PageResponse<CouponResponse> list(
            UUID projectId,
            String search,
            CouponType type,
            Boolean active,
            int offset,
            int limit
    ) {
        Specification<Coupon> specification = (root, query, criteriaBuilder) -> {
            Predicate predicate = criteriaBuilder.equal(root.get("projectId"), projectId);
            predicate = criteriaBuilder.and(predicate, criteriaBuilder.isNull(root.get("deletedAt")));
            if (StringUtils.hasText(search)) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                Predicate codeMatch = criteriaBuilder.like(criteriaBuilder.lower(root.get("code")), pattern);
                Predicate nameMatch = criteriaBuilder.like(criteriaBuilder.lower(root.get("name")), pattern);
                predicate = criteriaBuilder.and(predicate, criteriaBuilder.or(codeMatch, nameMatch));
            }
            if (type != null) {
                predicate = criteriaBuilder.and(predicate, criteriaBuilder.equal(root.get("type"), type));
            }
            if (active != null) {
                predicate = criteriaBuilder.and(predicate, criteriaBuilder.equal(root.get("active"), active));
            }
            return predicate;
        };

        Page<Coupon> page = couponRepository.findAll(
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
    public CouponResponse get(UUID projectId, String rawCode) {
        return toResponse(requireActiveCoupon(projectId, normalizeCode(rawCode)));
    }

    @Transactional
    public CouponResponse update(UUID projectId, String rawCode, UpdateCouponRequest request) {
        Coupon coupon = requireActiveCoupon(projectId, normalizeCode(rawCode));
        if (request.code() != null) {
            String newCode = normalizeCode(request.code());
            if (!newCode.equals(coupon.getCode())
                    && couponRepository.existsByProjectIdAndCodeAndDeletedAtIsNullAndIdNot(
                            projectId,
                            newCode,
                            coupon.getId()
                    )) {
                throw new ConflictException("Coupon code already exists: " + newCode);
            }
            coupon.setCode(newCode);
        }
        if (request.name() != null) {
            coupon.setName(requireName(request.name()));
        }
        if (request.type() != null) {
            coupon.setType(request.type());
        }
        if (request.unit() != null) {
            coupon.setUnit(MoneyUtils.scale(request.unit()));
        }
        if (request.maxRedemptions() != null) {
            coupon.setMaxRedemptions(request.maxRedemptions());
        }
        if (request.startDate() != null) {
            coupon.setStartDate(request.startDate());
        }
        if (request.expiryDate() != null) {
            coupon.setExpiryDate(request.expiryDate());
        }
        if (request.currency() != null) {
            coupon.setCurrency(normalizeCurrency(request.currency()));
        }

        validateCouponValues(
                coupon.getType(),
                coupon.getUnit(),
                coupon.getMaxRedemptions(),
                coupon.getStartDate(),
                coupon.getExpiryDate()
        );
        return toResponse(couponRepository.save(coupon));
    }

    @Transactional
    public CouponResponse updateStatus(UUID projectId, String rawCode, CouponStatusRequest request) {
        Coupon coupon = requireActiveCoupon(projectId, normalizeCode(rawCode));
        coupon.setActive(request.active());
        return toResponse(couponRepository.save(coupon));
    }

    @Transactional
    public void delete(UUID projectId, String rawCode) {
        Coupon coupon = requireActiveCoupon(projectId, normalizeCode(rawCode));
        coupon.setActive(false);
        coupon.setDeletedAt(Instant.now(clock));
        couponRepository.save(coupon);
    }

    @Transactional
    public AppliedCoupon validateForPricing(
            UUID projectId,
            UUID customerId,
            String rawCouponCode,
            String planCurrency,
            BigDecimal baseAmount,
            boolean lockForPurchase
    ) {
        String code = normalizeCode(rawCouponCode);
        Coupon coupon = (lockForPurchase
                ? couponRepository.findByProjectIdAndCodeForUpdate(projectId, code)
                : couponRepository.findByProjectIdAndCodeAndDeletedAtIsNull(projectId, code))
                .orElseThrow(() -> new ValidationException("Coupon code is invalid."));

        Instant now = Instant.now(clock);
        if (!coupon.isActive()) {
            throw new ValidationException("Coupon is not active.");
        }
        if (now.isBefore(coupon.getStartDate())) {
            throw new ValidationException("Coupon is not active yet.");
        }
        if (now.isAfter(coupon.getExpiryDate())) {
            throw new ValidationException("Coupon has expired.");
        }
        if (!coupon.getCurrency().equalsIgnoreCase(planCurrency)) {
            throw new ValidationException("Coupon currency does not match the plan currency.");
        }
        if (redemptionRepository.existsByProjectIdAndCouponIdAndCustomerId(projectId, coupon.getId(), customerId)) {
            throw new ValidationException("This coupon has already been redeemed by the customer.");
        }
        if (coupon.getMaxRedemptions() != null) {
            long redemptions = redemptionRepository.countByProjectIdAndCouponId(projectId, coupon.getId());
            if (redemptions >= coupon.getMaxRedemptions()) {
                throw new ValidationException("Coupon redemption limit has been reached.");
            }
        }

        BigDecimal safeBase = baseAmount == null ? MoneyUtils.zero() : MoneyUtils.scale(baseAmount);
        BigDecimal discount;
        if (coupon.getType() == CouponType.FIXED) {
            discount = coupon.getUnit().min(safeBase);
        } else {
            discount = MoneyUtils.scale(
                    safeBase.multiply(coupon.getUnit())
                            .divide(BigDecimal.valueOf(100), 6, MoneyUtils.ROUNDING)
            ).min(safeBase);
        }
        BigDecimal finalAmount = MoneyUtils.scale(safeBase.subtract(discount));
        return new AppliedCoupon(coupon, discount, finalAmount);
    }

    @Transactional
    public void recordRedemption(UUID projectId, UUID couponId, UUID customerId, UUID transactionId) {
        CouponRedemption redemption = new CouponRedemption();
        redemption.setProjectId(projectId);
        redemption.setCouponId(couponId);
        redemption.setCustomerId(customerId);
        redemption.setTransactionId(transactionId);
        redemption.setRedeemedAt(Instant.now(clock));
        redemptionRepository.saveAndFlush(redemption);
    }

    private Coupon requireActiveCoupon(UUID projectId, String code) {
        return couponRepository.findByProjectIdAndCodeAndDeletedAtIsNull(projectId, code)
                .orElseThrow(() -> new ResourceNotFoundException("Coupon not found: " + code));
    }

    private void validateCouponValues(
            CouponType type,
            BigDecimal unit,
            Integer maxRedemptions,
            Instant startDate,
            Instant expiryDate
    ) {
        if (type == null) {
            throw new ValidationException("Coupon type is required.");
        }
        if (unit == null) {
            throw new ValidationException("Coupon unit is required.");
        }
        BigDecimal scaledUnit = MoneyUtils.scale(unit);
        if (type == CouponType.FIXED && scaledUnit.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ValidationException("FIXED coupon unit must be greater than zero.");
        }
        if (type == CouponType.PERCENTAGE
                && (scaledUnit.compareTo(BigDecimal.ZERO) < 0
                || scaledUnit.compareTo(BigDecimal.valueOf(100)) > 0)) {
            throw new ValidationException("PERCENTAGE coupon unit must be between 0 and 100.");
        }
        if (maxRedemptions != null && maxRedemptions < 1) {
            throw new ValidationException("Coupon maxRedemptions must be at least 1 when provided.");
        }
        if (startDate == null || expiryDate == null) {
            throw new ValidationException("Coupon startDate and expiryDate are required.");
        }
        if (!expiryDate.isAfter(startDate)) {
            throw new ValidationException("Coupon expiryDate must be after startDate.");
        }
        if (!expiryDate.isAfter(Instant.now(clock))) {
            throw new ValidationException("Coupon expiryDate must be in the future.");
        }
    }

    private String normalizeCode(String rawCode) {
        if (!StringUtils.hasText(rawCode)) {
            throw new ValidationException("Coupon code is required.");
        }
        String code = rawCode.trim().toUpperCase(Locale.ROOT);
        if (!CODE_PATTERN.matcher(code).matches()) {
            throw new ValidationException(
                    "Coupon code must be 3-80 characters using letters, numbers, underscore or hyphen."
            );
        }
        return code;
    }

    private String requireName(String rawName) {
        if (!StringUtils.hasText(rawName)) {
            throw new ValidationException("Coupon name is required.");
        }
        return rawName.trim();
    }

    private String normalizeCurrency(String rawCurrency) {
        if (!StringUtils.hasText(rawCurrency) || rawCurrency.trim().length() != 3) {
            throw new ValidationException("Coupon currency must be a 3-letter ISO code.");
        }
        return rawCurrency.trim().toUpperCase(Locale.ROOT);
    }

    private CouponResponse toResponse(Coupon coupon) {
        long redemptions = redemptionRepository.countByProjectIdAndCouponId(coupon.getProjectId(), coupon.getId());
        return new CouponResponse(
                coupon.getId(),
                coupon.getCode(),
                coupon.getName(),
                coupon.getType(),
                coupon.getUnit(),
                coupon.getMaxRedemptions(),
                redemptions,
                coupon.getStartDate(),
                coupon.getExpiryDate(),
                coupon.getCurrency(),
                coupon.isActive(),
                coupon.getCreatedAt(),
                coupon.getUpdatedAt()
        );
    }

    public record AppliedCoupon(Coupon coupon, BigDecimal discountAmount, BigDecimal finalAmount) {
    }
}
