# Interview Q&A

## 1. What is StageFlow?
StageFlow is a ticketing system portfolio project focused on queue-based entry control, Redis distributed lock, and reservation data consistency.

## 2. Why did you build a ticketing project?
Because ticketing exposes real backend concerns better than simple CRUD projects: traffic spikes, contention on the same resource, and strict consistency requirements.

## 3. What problem does the queue solve?
The queue prevents all users from reaching the reservation API at once. Only users with a valid queue token can proceed to reservation.

## 4. What problem does Redis lock solve?
Redis lock protects the critical section around seat reservation so that two users cannot reserve the same seat at the same time.

## 5. Why not rely only on the database?
A database alone can help with consistency, but Redis lock makes the seat-level contention strategy explicit and easier to explain in a distributed environment.

## 6. What are the core domain models?
Event, Schedule, Seat, Reservation, and User.

## 7. How is cache used?
Seat list queries can use cache, and cache is evicted when reservation state changes so that stale seat status is not served.

## 8. How do you validate the design?
With backend tests for reservation flow, queue token validation, queue service behavior, seat cache usage, and cache eviction, plus frontend build verification.

## 9. What are the limitations of the current version?
The project intentionally keeps authentication and payment out of the core scope so it can focus on queue, lock, reservation flow, and consistency.

## 10. What would you improve next?
I would strengthen integration tests, formalize reservation confirmation flow, improve operational queue policies, and add more deployment automation.
