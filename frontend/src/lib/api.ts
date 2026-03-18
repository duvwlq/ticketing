import type {
  ApiError,
  EventDetail,
  EventItem,
  QueueEntry,
  QueueJoin,
  QueuePosition,
  ReservationSuccess,
  ReservationSummary,
  Seat
} from "../types";

type EventSummaryApi = {
  eventId: number;
  title: string;
  venue: string;
  description: string;
  schedules: Array<{
    scheduleId: number;
    showTime: string;
  }>;
};

type EventDetailApi = {
  eventId: number;
  title: string;
  venue: string;
  description: string;
  schedules: Array<{
    scheduleId: number;
    startAt: string;
  }>;
};

type ReservationApi = {
  reservationId: number;
  userId: number;
  seatId: number;
  reservationStatus: string;
  reservedAt: string;
};

type ReservationSummaryApi = {
  reservationId: number;
  seatId: number;
  seatNumber: string;
  scheduleId: number;
  showTime: string;
  reservationStatus: string;
  seatStatus: string;
  reservedAt: string;
};

async function request<T>(input: string, init?: RequestInit): Promise<T> {
  const response = await fetch(input, {
    headers: {
      "Content-Type": "application/json",
      ...(init?.headers ?? {})
    },
    ...init
  });

  if (!response.ok) {
    let error: ApiError = {
      status: response.status,
      code: "UNKNOWN_ERROR",
      message: "요청 처리에 실패했습니다."
    };

    try {
      error = (await response.json()) as ApiError;
    } catch {
      error.message = response.statusText || error.message;
    }

    throw error;
  }

  return (await response.json()) as T;
}

function mapEventSummary(item: EventSummaryApi): EventItem {
  return {
    id: item.eventId,
    title: item.title,
    venue: item.venue,
    description: item.description,
    schedules: item.schedules.map((schedule) => ({
      id: schedule.scheduleId,
      showTime: schedule.showTime
    }))
  };
}

function mapEventDetail(item: EventDetailApi): EventDetail {
  return {
    id: item.eventId,
    title: item.title,
    venue: item.venue,
    description: item.description,
    schedules: item.schedules.map((schedule) => ({
      id: schedule.scheduleId,
      showTime: schedule.startAt
    }))
  };
}

function mapReservation(item: ReservationApi): ReservationSuccess {
  return {
    reservationId: item.reservationId,
    userId: item.userId,
    seatId: item.seatId,
    status: item.reservationStatus,
    reservedAt: item.reservedAt
  };
}

export function fetchEvents() {
  return request<EventSummaryApi[]>("/events").then((items) => items.map(mapEventSummary));
}

export function fetchEventDetail(eventId: string) {
  return request<EventDetailApi>(`/events/${eventId}`).then(mapEventDetail);
}

export function fetchSeats(scheduleId: string) {
  return request<Seat[]>(`/schedules/${scheduleId}/seats`);
}

export function joinQueue(eventId: string, userId: number) {
  return request<QueueJoin>(`/events/${eventId}/queue?userId=${userId}`, {
    method: "POST"
  });
}

export function fetchQueuePosition(eventId: string, queueToken: string) {
  return request<QueuePosition>(`/events/${eventId}/queue/position?queueToken=${encodeURIComponent(queueToken)}`);
}

export function allowNextUsers(eventId: string, count = 1) {
  return request<QueueEntry[]>(`/events/${eventId}/queue/allow?count=${count}`, {
    method: "POST"
  });
}

export function fetchQueueEntry(eventId: string, queueToken: string) {
  return request<QueueEntry>(`/events/${eventId}/queue/enter?queueToken=${encodeURIComponent(queueToken)}`);
}

export function createReservation(seatId: number, userId: number, queueToken: string) {
  return request<ReservationApi>("/reservations", {
    method: "POST",
    headers: {
      "X-Queue-Token": queueToken
    },
    body: JSON.stringify({ seatId, userId })
  }).then(mapReservation);
}

export function fetchUserReservations(userId: number) {
  return request<ReservationSummaryApi[]>(`/users/${userId}/reservations`).then((items) =>
    items.map((item) => ({
      reservationId: item.reservationId,
      seatId: item.seatId,
      seatNumber: item.seatNumber,
      scheduleId: item.scheduleId,
      showTime: item.showTime,
      reservationStatus: item.reservationStatus,
      seatStatus: item.seatStatus,
      reservedAt: item.reservedAt
    }))
  );
}
