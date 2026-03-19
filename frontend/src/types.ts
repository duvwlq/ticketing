export const DEMO_USER_ID = 1;

export type ScheduleSummary = {
  id: number;
  showTime: string;
};

export type EventItem = {
  id: number;
  title: string;
  venue: string;
  description: string;
  schedules: ScheduleSummary[];
};

export type EventDetail = EventItem;

export type SeatStatus = "AVAILABLE" | "RESERVED" | "SOLD";

export type Seat = {
  id: number;
  seatNumber: string;
  price: number;
  status: SeatStatus;
};

export type QueueJoin = {
  queueToken: string;
  userId: number;
  eventId: number;
  position: number;
};

export type QueuePosition = {
  queueToken: string;
  eventId: number;
  position: number;
  estimatedWaitSeconds: number;
};

export type QueueEntry = {
  queueToken: string;
  eventId: number;
  enterAllowed: boolean;
  expiresInSeconds: number;
};

export type ReservationStatus = "PENDING" | "CONFIRMED" | "CANCELLED";

export type ReservationSuccess = {
  reservationId: number;
  userId: number;
  seatId: number;
  status: ReservationStatus;
  reservedAt?: string;
};

export type ReservationSummary = {
  reservationId: number;
  seatId: number;
  seatNumber: string;
  scheduleId: number;
  showTime: string;
  reservationStatus: ReservationStatus;
  seatStatus: SeatStatus;
  reservedAt: string;
};

export type ReservationDetail = {
  reservationId: number;
  userId: number;
  userName: string;
  eventId: number;
  eventTitle: string;
  scheduleId: number;
  scheduleStartAt: string;
  seatId: number;
  seatNumber: string;
  seatStatus: SeatStatus;
  reservationStatus: ReservationStatus;
  reservedAt: string;
};

export type ApiError = {
  status: number;
  code: string;
  message: string;
  timestamp?: string;
};
