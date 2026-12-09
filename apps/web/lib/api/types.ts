export type QueueStatus = "WAITING" | "ALLOWED" | "EXPIRED" | "CONSUMED";
export type SeatStatus = "AVAILABLE" | "HELD" | "SOLD";
export type ReservationStatus = "PENDING" | "CONFIRMED" | "CANCELLED" | "EXPIRED";
export type PaymentOrderStatus =
  | "PROCESSING"
  | "PAYMENT_FAILED"
  | "PAID"
  | "CANCEL_PENDING"
  | "CANCELLED"
  | "COMPENSATION_REQUIRED"
  | "MANUAL_REVIEW";
export type PaymentAttemptStatus = "REQUESTED" | "APPROVED" | "DECLINED" | "UNKNOWN" | "FAILED";
export type PaymentStatus =
  | "CAPTURED"
  | "REFUND_PENDING"
  | "REFUNDED"
  | "COMPENSATION_REQUIRED"
  | "MANUAL_REVIEW";

export interface EventSummary {
  id: number;
  title: string;
  venue: string;
  bookingOpenAt: string;
  bookingCloseAt: string;
}

export interface EventSchedule {
  id: number;
  startsAt: string;
  bookingStartAt: string;
}

export interface EventDetail extends EventSummary {
  schedules: EventSchedule[];
}

export interface QueueEntry {
  token: string;
  eventId: number;
  userId: number;
  position: number;
  status: QueueStatus;
  allowed: boolean;
  expiresAt: string;
}

export interface Seat {
  id: number;
  seatNumber: string;
  grade: string;
  price: number;
  status: SeatStatus;
}

export interface Reservation {
  reservationId: number;
  userId: number;
  seatId: number;
  status: ReservationStatus;
  seatStatus: SeatStatus;
  reservedAt: string;
  expiresAt: string;
}

export interface ReservationTransition {
  reservationId: number;
  status: ReservationStatus;
  seatStatus: SeatStatus;
}

export interface ConfirmedReservation extends ReservationTransition {
  status: "CONFIRMED";
  seatStatus: "SOLD";
  confirmedAt: string;
}

export interface CancelledReservation extends ReservationTransition {
  status: "CANCELLED";
  seatStatus: "AVAILABLE";
  cancelledAt: string;
}

export interface Payment {
  orderId: number;
  reservationId: number;
  amount: number;
  currency: string;
  status: PaymentOrderStatus;
  attemptStatus: PaymentAttemptStatus;
  paymentStatus: PaymentStatus | null;
  refundedAmount: number;
  createdAt: string;
  updatedAt: string;
}

export interface ErrorResponse {
  code: string;
  message: string;
  timestamp: string;
}

export interface AdmissionResult {
  eventId: number;
  processedAt: string;
  allowedCount: number;
  allowedTokens: string[];
}

export interface ExpirationResult {
  processedAt: string;
  expiredCount: number;
  expiredReservationIds: number[];
}
