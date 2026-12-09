import type {
  AdmissionResult,
  CancelledReservation,
  EventDetail,
  EventSummary,
  ExpirationResult,
  QueueEntry,
  Reservation,
  Seat,
  Payment,
} from "./types";
import {
  authorizedRequest,
  request,
  type BasicCredential,
} from "./transport";

export { ApiError } from "./transport";
export type { BasicCredential } from "./transport";

export const ticketingApi = {
  listEvents(signal?: AbortSignal) {
    return request<EventSummary[]>("/events", { signal });
  },

  getEvent(eventId: number, signal?: AbortSignal) {
    return request<EventDetail>(`/events/${eventId}`, { signal });
  },

  createQueueEntry(eventId: number, credential: BasicCredential | undefined, signal?: AbortSignal) {
    return authorizedRequest<QueueEntry>("/queue/entries", credential, {
      method: "POST",
      body: { eventId },
      signal,
    });
  },

  getQueueEntry(token: string, credential: BasicCredential | undefined, signal?: AbortSignal) {
    return authorizedRequest<QueueEntry>(
      `/queue/entries/${encodeURIComponent(token)}`,
      credential,
      { signal },
    );
  },

  listSeats(scheduleId: number, signal?: AbortSignal) {
    return request<Seat[]>(`/schedules/${scheduleId}/seats`, { signal });
  },

  createReservation(
    token: string,
    seatId: number,
    credential: BasicCredential | undefined,
    signal?: AbortSignal,
  ) {
    return authorizedRequest<Reservation>("/reservations", credential, {
      method: "POST",
      headers: { "X-Queue-Token": token },
      body: { seatId },
      signal,
    });
  },

  getReservation(reservationId: number, credential: BasicCredential | undefined, signal?: AbortSignal) {
    return authorizedRequest<Reservation>(`/reservations/${reservationId}`, credential, { signal });
  },

  initiatePayment(
    reservationId: number,
    idempotencyKey: string,
    credential: BasicCredential | undefined,
    signal?: AbortSignal,
  ) {
    return authorizedRequest<Payment>("/payments", credential, {
      method: "POST",
      headers: { "Idempotency-Key": idempotencyKey },
      body: { reservationId },
      signal,
    });
  },

  getPayment(orderId: number, credential: BasicCredential | undefined, signal?: AbortSignal) {
    return authorizedRequest<Payment>(`/payments/${orderId}`, credential, { signal });
  },

  retryPayment(
    orderId: number,
    idempotencyKey: string,
    credential: BasicCredential | undefined,
    signal?: AbortSignal,
  ) {
    return authorizedRequest<Payment>(`/payments/${orderId}/retry`, credential, {
      method: "POST",
      headers: { "Idempotency-Key": idempotencyKey },
      signal,
    });
  },

  cancelPayment(
    orderId: number,
    idempotencyKey: string,
    credential: BasicCredential | undefined,
    signal?: AbortSignal,
  ) {
    return authorizedRequest<Payment>(`/payments/${orderId}/cancel`, credential, {
      method: "POST",
      headers: { "Idempotency-Key": idempotencyKey },
      signal,
    });
  },

  cancelReservation(reservationId: number, credential: BasicCredential | undefined, signal?: AbortSignal) {
    return authorizedRequest<CancelledReservation>(`/reservations/${reservationId}/cancel`, credential, {
      method: "POST",
      signal,
    });
  },

  admitQueue(
    eventId: number,
    limit: number,
    credential: BasicCredential | undefined,
    signal?: AbortSignal,
  ) {
    return authorizedRequest<AdmissionResult>(`/demo/events/${eventId}/admit?limit=${limit}`, credential, {
      method: "POST",
      signal,
    });
  },

  expireReservations(credential: BasicCredential | undefined, signal?: AbortSignal) {
    return authorizedRequest<ExpirationResult>("/demo/reservations/expire", credential, {
      method: "POST",
      signal,
    });
  },
};
