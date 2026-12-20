package com.g2rain.knowledge.client.ontology;

public record OntologyAvailability(boolean available, String message) {

    public static OntologyAvailability ok() {
        return new OntologyAvailability(true, "OK");
    }

    public static OntologyAvailability unavailable(String message) {
        return new OntologyAvailability(false, message == null ? "UNAVAILABLE" : message);
    }
}
