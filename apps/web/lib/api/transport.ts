import type { ErrorResponse } from "./types";

const BACKEND_PATH = "/backend";

type RequestOptions = Omit<RequestInit, "body"> & {
  body?: unknown;
  credential?: BasicCredential;
};

export interface BasicCredential {
  username: string;
  password: string;
}

export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    message: string,
    readonly timestamp?: string,
    readonly retryAfterSeconds?: number,
    options?: ErrorOptions,
  ) {
    super(message, options);
    this.name = "ApiError";
  }
}

export async function request<T>(
  path: string,
  options: RequestOptions = {},
): Promise<T> {
  const { credential, ...requestOptions } = options;
  const headers = new Headers(options.headers);
  headers.set("Accept", "application/json");
  if (credential) {
    headers.set("Authorization", encodeBasicCredential(credential));
  } else {
    headers.delete("Authorization");
  }
  if (options.body !== undefined) {
    headers.set("Content-Type", "application/json");
  }

  let response: Response;
  try {
    response = await fetch(`${BACKEND_PATH}${path}`, {
      ...requestOptions,
      headers,
      body: options.body === undefined ? undefined : JSON.stringify(options.body),
      cache: "no-store",
    });
  } catch (cause) {
    throw new ApiError(
      0,
      "NETWORK_ERROR",
      "백엔드 API에 연결할 수 없습니다.",
      undefined,
      undefined,
      { cause },
    );
  }

  if (!response.ok) {
    const error = await readError(response);
    throw new ApiError(
      response.status,
      error.code,
      error.message,
      error.timestamp,
      parseRetryAfter(response.headers.get("Retry-After")),
    );
  }

  return (await response.json()) as T;
}

export async function authorizedRequest<T>(
  path: string,
  credential: BasicCredential | undefined,
  options: Omit<RequestOptions, "credential"> = {},
) {
  if (!credential?.username.trim() || !credential.password) {
    throw new ApiError(401, "UNAUTHENTICATED", "Session credential is required");
  }
  return request<T>(path, { ...options, credential });
}

function encodeBasicCredential(credential: BasicCredential) {
  return `Basic ${window.btoa(`${credential.username}:${credential.password}`)}`;
}

function parseRetryAfter(value: string | null) {
  if (value === null || !/^\d+$/.test(value)) {
    return undefined;
  }
  const seconds = Number(value);
  return Number.isSafeInteger(seconds) && seconds > 0 ? seconds : undefined;
}

async function readError(response: Response): Promise<ErrorResponse> {
  try {
    const payload: unknown = await response.json();
    if (isErrorResponse(payload)) {
      return payload;
    }
  } catch {
    // Fall through to the contract-safe fallback below.
  }
  return {
    code: "UNEXPECTED_RESPONSE",
    message: `예상하지 못한 API 응답입니다. (${response.status})`,
    timestamp: new Date().toISOString(),
  };
}

function isErrorResponse(payload: unknown): payload is ErrorResponse {
  if (typeof payload !== "object" || payload === null) {
    return false;
  }
  const candidate = payload as Partial<ErrorResponse>;
  return typeof candidate.code === "string"
    && typeof candidate.message === "string"
    && typeof candidate.timestamp === "string";
}
