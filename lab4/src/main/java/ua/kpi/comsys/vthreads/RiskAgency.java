package ua.kpi.comsys.vthreads;

@FunctionalInterface
public interface RiskAgency {

    RiskScore assess(CreditRequest request);
}
