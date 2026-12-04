package com.yubi.bondpricing.api;

import com.yubi.bondpricing.api.dto.CreateBondRequest;
import com.yubi.bondpricing.api.dto.ElasticityRequest;
import com.yubi.bondpricing.api.dto.PriceRequest;
import com.yubi.bondpricing.api.dto.YieldRequest;
import com.yubi.bondpricing.api.error.BondNotFoundException;
import com.yubi.bondpricing.api.error.SolverConvergenceException;
import com.yubi.bondpricing.domain.Bond;
import com.yubi.bondpricing.domain.CashFlow;
import com.yubi.bondpricing.repository.BondRepository;
import com.yubi.bondpricing.service.CashFlowScheduleGenerator;
import com.yubi.bondpricing.service.DiscountingEngine;
import com.yubi.bondpricing.service.DurationConvexityCalculator;
import com.yubi.bondpricing.service.ElasticityService;
import com.yubi.bondpricing.service.YieldSolver;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/bonds")
public class BondController {

    private final BondRepository bondRepository;
    private final CashFlowScheduleGenerator scheduleGenerator;
    private final DiscountingEngine discountingEngine;
    private final YieldSolver yieldSolver;
    private final DurationConvexityCalculator riskCalculator;
    private final ElasticityService elasticityService;

    public BondController(
            BondRepository bondRepository,
            CashFlowScheduleGenerator scheduleGenerator,
            DiscountingEngine discountingEngine,
            YieldSolver yieldSolver,
            DurationConvexityCalculator riskCalculator,
            ElasticityService elasticityService
    ) {
        this.bondRepository = bondRepository;
        this.scheduleGenerator = scheduleGenerator;
        this.discountingEngine = discountingEngine;
        this.yieldSolver = yieldSolver;
        this.riskCalculator = riskCalculator;
        this.elasticityService = elasticityService;
    }

    @PostMapping
    public ResponseEntity<Bond> createBond(@Valid @RequestBody CreateBondRequest request) {
        if (!request.maturityDate().isAfter(request.issueDate())) {
            throw new IllegalArgumentException("maturityDate must be after issueDate");
        }
        String id = UUID.randomUUID().toString().substring(0, 8);
        Bond bond = new Bond(
                id,
                request.issueDate(),
                request.maturityDate(),
                request.faceValue(),
                request.couponRate(),
                request.frequency(),
                request.dayCount()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(bondRepository.save(bond));
    }

    @GetMapping("/{id}/cashflows")
    public List<CashFlow> getCashFlows(@PathVariable String id) {
        Bond bond = findBond(id);
        return scheduleGenerator.generate(bond);
    }

    @PostMapping("/{id}/price")
    public DiscountingEngine.PricingResult priceBond(
            @PathVariable String id,
            @Valid @RequestBody PriceRequest request
    ) {
        Bond bond = findBond(id);
        LocalDate settlement = request.settlementDate() != null ? request.settlementDate() : bond.issueDate();
        return discountingEngine.price(bond, request.yield(), settlement);
    }

    @PostMapping("/{id}/yield")
    public YieldSolver.YieldResult solveYield(
            @PathVariable String id,
            @Valid @RequestBody YieldRequest request
    ) {
        Bond bond = findBond(id);
        LocalDate settlement = request.settlementDate() != null ? request.settlementDate() : bond.issueDate();
        YieldSolver.YieldResult result = yieldSolver.solveYield(bond, request.marketPrice(), settlement);
        if (!result.converged()) {
            throw new SolverConvergenceException("Yield solver failed to converge for marketPrice=" + request.marketPrice());
        }
        return result;
    }

    @GetMapping("/{id}/risk")
    public DurationConvexityCalculator.RiskMetrics getRiskMetrics(
            @PathVariable String id,
            @RequestParam BigDecimal yield,
            @RequestParam(required = false) LocalDate settlementDate
    ) {
        Bond bond = findBond(id);
        LocalDate settlement = settlementDate != null ? settlementDate : bond.issueDate();
        return riskCalculator.calculate(bond, yield, settlement);
    }

    @PostMapping("/{id}/elasticity")
    public ElasticityService.ElasticityResult computeElasticity(
            @PathVariable String id,
            @Valid @RequestBody ElasticityRequest request
    ) {
        Bond bond = findBond(id);
        BigDecimal basePrice = request.basePrice() != null ? request.basePrice() : bond.faceValue();
        return elasticityService.adjustForDemand(
                basePrice,
                request.orderSize(),
                request.availableLiquidity(),
                request.sensitivityFactor()
        );
    }

    private Bond findBond(String id) {
        return bondRepository.findById(id).orElseThrow(() -> new BondNotFoundException(id));
    }
}