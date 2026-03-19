import { createBrowserRouter } from "react-router-dom";
import { AppShell } from "./ui/AppShell";
import { EventsPage } from "./pages/EventsPage";
import { EventDetailPage } from "./pages/EventDetailPage";
import { QueuePage } from "./pages/QueuePage";
import { SeatsPage } from "./pages/SeatsPage";
import { ReservationResultPage } from "./pages/ReservationResultPage";
import { ReservationDetailPage } from "./pages/ReservationDetailPage";
import { UserReservationsPage } from "./pages/UserReservationsPage";
import { SystemPage } from "./pages/SystemPage";

export const router = createBrowserRouter([
  {
    path: "/",
    element: <AppShell />,
    children: [
      {
        index: true,
        element: <EventsPage />
      },
      {
        path: "events/:eventId",
        element: <EventDetailPage />
      },
      {
        path: "events/:eventId/queue",
        element: <QueuePage />
      },
      {
        path: "events/:eventId/schedules/:scheduleId/seats",
        element: <SeatsPage />
      },
      {
        path: "reservation/result",
        element: <ReservationResultPage />
      },
      {
        path: "reservations/:reservationId",
        element: <ReservationDetailPage />
      },
      {
        path: "users/:userId/reservations",
        element: <UserReservationsPage />
      },
      {
        path: "system",
        element: <SystemPage />
      }
    ]
  }
]);
