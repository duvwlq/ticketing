"use client";

import {
  createContext,
  type ReactNode,
  useContext,
  useEffect,
  useRef,
  useState,
} from "react";
import type { BasicCredential } from "@/lib/api/client";

const SESSION_STORAGE_KEY = "stageflow.demo-session.v2";

export const SEED_USERS = [
  { username: "user11", userId: 11 },
  { username: "user12", userId: 12 },
  { username: "user13", userId: 13 },
] as const;

export interface DemoSession {
  userId: number;
  eventId?: number;
  scheduleId?: number;
  queueToken?: string;
  reservationId?: number;
  paymentOrderId?: number;
}

interface DemoCredentials {
  user?: BasicCredential;
  operator?: BasicCredential;
}

interface DemoState {
  session: DemoSession;
  credentials: DemoCredentials;
}

interface DemoSessionContextValue extends DemoState {
  hydrated: boolean;
  updateSession: (changes: Partial<DemoSession>) => void;
  setUserCredential: (credential: BasicCredential) => void;
  setOperatorCredential: (credential: BasicCredential) => void;
  resetSession: () => void;
}

const DEFAULT_STATE: DemoState = {
  session: { userId: 11 },
  credentials: {},
};

const DemoSessionContext = createContext<DemoSessionContextValue | null>(null);

export function DemoSessionProvider({ children }: { children: ReactNode }) {
  const [state, setState] = useState<DemoState>(DEFAULT_STATE);
  const stateRef = useRef<DemoState>(DEFAULT_STATE);
  const [hydrated, setHydrated] = useState(false);

  useEffect(() => {
    const stored = readStoredState();
    stateRef.current = stored;
    setState(stored);
    setHydrated(true);
  }, []);

  function commitState(next: DemoState) {
    window.sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify(next));
    stateRef.current = next;
    setState(next);
  }

  function updateSession(changes: Partial<DemoSession>) {
    const current = stateRef.current;
    commitState({ ...current, session: { ...current.session, ...changes } });
  }

  function setUserCredential(credential: BasicCredential) {
    const selectedUser = SEED_USERS.find((user) => user.username === credential.username);
    const current = stateRef.current;
    commitState({
      session: {
        ...current.session,
        userId: selectedUser?.userId ?? current.session.userId,
      },
      credentials: { ...current.credentials, user: credential },
    });
  }

  function setOperatorCredential(credential: BasicCredential) {
    const current = stateRef.current;
    commitState({ ...current, credentials: { ...current.credentials, operator: credential } });
  }

  function resetSession() {
    window.sessionStorage.removeItem(SESSION_STORAGE_KEY);
    stateRef.current = DEFAULT_STATE;
    setState(DEFAULT_STATE);
  }

  return (
    <DemoSessionContext.Provider value={{
      ...state,
      hydrated,
      updateSession,
      setUserCredential,
      setOperatorCredential,
      resetSession,
    }}>
      {children}
    </DemoSessionContext.Provider>
  );
}

export function useDemoSession() {
  const context = useContext(DemoSessionContext);
  if (!context) {
    throw new Error("useDemoSession must be used within DemoSessionProvider");
  }
  return context;
}

function readStoredState(): DemoState {
  try {
    const stored = window.sessionStorage.getItem(SESSION_STORAGE_KEY);
    if (!stored) return DEFAULT_STATE;
    const parsed = JSON.parse(stored) as Partial<DemoState>;
    return {
      session: normalizeSession(parsed.session),
      credentials: {
        user: normalizeCredential(parsed.credentials?.user),
        operator: normalizeCredential(parsed.credentials?.operator),
      },
    };
  } catch {
    return DEFAULT_STATE;
  }
}

function normalizeSession(session: DemoSession | undefined): DemoSession {
  if (!session) return DEFAULT_STATE.session;
  return {
    userId: isPositiveInteger(session.userId) ? session.userId : DEFAULT_STATE.session.userId,
    eventId: optionalPositiveInteger(session.eventId),
    scheduleId: optionalPositiveInteger(session.scheduleId),
    queueToken: typeof session.queueToken === "string" ? session.queueToken : undefined,
    reservationId: optionalPositiveInteger(session.reservationId),
    paymentOrderId: optionalPositiveInteger(session.paymentOrderId),
  };
}

function normalizeCredential(credential: BasicCredential | undefined) {
  if (!credential || !credential.username.trim() || !credential.password) return undefined;
  return { username: credential.username, password: credential.password };
}

function optionalPositiveInteger(value: unknown) {
  return isPositiveInteger(value) ? value : undefined;
}

function isPositiveInteger(value: unknown): value is number {
  return typeof value === "number" && Number.isInteger(value) && value > 0;
}
