import type {
  PaymentAttemptStatus,
  PaymentOrderStatus,
  PaymentStatus,
  QueueStatus,
  ReservationStatus,
  SeatStatus,
} from "@/lib/api/types";

type Status =
  | QueueStatus
  | ReservationStatus
  | SeatStatus
  | PaymentOrderStatus
  | PaymentAttemptStatus
  | PaymentStatus;

export function StatusBadge({ status }: { status: Status }) {
  return <span className={`status-badge status-${status.toLowerCase()}`}>{status}</span>;
}
