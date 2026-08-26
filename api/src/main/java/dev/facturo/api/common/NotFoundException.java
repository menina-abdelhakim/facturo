package dev.facturo.api.common;

public class NotFoundException extends RuntimeException {

	public NotFoundException(String message) {
		super(message);
	}

	public static NotFoundException of(String entity, Object id) {
		return new NotFoundException("%s introuvable : %s".formatted(entity, id));
	}
}
