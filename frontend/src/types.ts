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

export type Seat = {
  id: number;
  seatNumber: string;
  price: number;
  status: "AVAILABLE" | "RESERVED" | "SOLD";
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

export type ReservationSuccess = {
  reservationId: number;
  userId: number;
  seatId: number;
  status: string;
  reservedAt?: string;
};

export type ReservationSummary = {
  reservationId: number;
  seatId: number;
  seatNumber: string;
  scheduleId: number;
  showTime: string;
  reservationStatus: string;
  seatStatus: string;
  reservedAt: string;
};

export type ApiError = {
  status: number;
  code: string;
  message: string;
  timestamp?: string;
};
