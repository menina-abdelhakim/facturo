package dev.facturo.api.common;

/** Une opération refusée par une règle métier, pas par une erreur technique. */
public class BusinessRuleException extends RuntimeException {

	public BusinessRuleException(String message) {
		super(message);
	}
}
