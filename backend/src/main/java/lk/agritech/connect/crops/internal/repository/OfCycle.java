package lk.agritech.connect.crops.internal.repository;

/**
 * A saved record with the ID of its crop cycle, for reading the records of many cycles at
 * once (ATC-024).
 *
 * @param <T> the kind of record
 */
public record OfCycle<T>(long cycleId, T row) {

}
