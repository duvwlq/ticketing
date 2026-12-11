import { spawnSync } from "node:child_process";
import { randomBytes } from "node:crypto";
import { existsSync, readFileSync, readdirSync, rmSync } from "node:fs";
import { join } from "node:path";

const containerName = `stageflow-ticketing-e2e-${randomBytes(6).toString("hex")}`;
const artifactRoots = ["test-results", "playwright-report"];

function run(command, args, options = {}) {
  const result = spawnSync(command, args, {
    stdio: options.stdio ?? "inherit",
    env: options.env ?? process.env,
    shell: options.shell ?? false,
    encoding: "utf8",
  });
  if (result.error) throw result.error;
  return result;
}

function captureDocker(args) {
  return run("docker", args, { stdio: "pipe" });
}

function removeOwnedContainer(containerId) {
  if (containerId) {
    run("docker", ["rm", "--force", containerId], { stdio: "ignore" });
  }
}

function runNpm(args, env) {
  const windows = process.platform === "win32";
  return run(windows ? "npm.cmd" : "npm", args, { env, shell: windows });
}

function sleep(milliseconds) {
  return new Promise((resolve) => setTimeout(resolve, milliseconds));
}

function assertCredentialsAbsentFromArtifacts(credentials) {
  const needles = credentials.flatMap(({ username, password }) => [
    password,
    Buffer.from(`${username}:${password}`).toString("base64"),
  ]).map((value) => Buffer.from(value));
  let credentialPersisted = false;

  for (const root of artifactRoots) {
    if (!existsSync(root)) continue;
    for (const file of walkFiles(root)) {
      const content = readFileSync(file);
      if (needles.some((needle) => content.includes(needle))) {
        credentialPersisted = true;
        break;
      }
    }
  }
  if (credentialPersisted) {
    removeTestArtifacts();
    process.stderr.write("E2E credential artifact was detected and removed.\n");
    return false;
  }
  return true;
}

function removeTestArtifacts() {
  for (const root of artifactRoots) {
    rmSync(root, { recursive: true, force: true });
  }
}

function walkFiles(directory) {
  return readdirSync(directory, { withFileTypes: true }).flatMap((entry) => {
    const path = join(directory, entry.name);
    return entry.isDirectory() ? walkFiles(path) : [path];
  });
}

const started = run("docker", [
  "run", "--detach", "--rm",
  "--name", containerName,
  "--env", "MYSQL_DATABASE=ticketing",
  "--env", "MYSQL_USER=ticketing",
  "--env", "MYSQL_PASSWORD=ticketing",
  "--env", "MYSQL_ROOT_PASSWORD=e2e-root-only",
  "--publish", "127.0.0.1::3306",
  "mysql:8.4.8",
], { stdio: "pipe" });

if (started.status !== 0) {
  process.stderr.write(started.stderr);
  process.exit(started.status ?? 1);
}

let exitCode = 1;
const containerId = started.stdout.trim();
try {
  let ready = false;
  for (let attempt = 0; attempt < 60; attempt += 1) {
    const readiness = run("docker", [
      "exec", containerName, "mysqladmin", "ping",
      "--host=127.0.0.1", "--user=ticketing", "--password=ticketing", "--silent",
    ], { stdio: "ignore" });
    if (readiness.status === 0) {
      ready = true;
      break;
    }
    await sleep(500);
  }

  if (!ready) {
    run("docker", ["logs", containerName]);
    throw new Error("MySQL E2E container did not become ready.");
  }

  const publishedPort = captureDocker(["port", containerId, "3306/tcp"]);
  if (publishedPort.status !== 0) {
    throw new Error("Could not determine the E2E MySQL port.");
  }
  const portMatch = publishedPort.stdout.trim().match(/127\.0\.0\.1:(\d+)$/);
  if (!portMatch) {
    throw new Error("E2E MySQL must publish only on loopback.");
  }
  const databasePort = Number(portMatch[1]);

  const userPassword = randomBytes(24).toString("base64url");
  const operatorPassword = randomBytes(24).toString("base64url");
  const test = runNpm(["run", "test:e2e:playwright", "--", ...process.argv.slice(2)], {
    ...process.env,
    TICKETING_USER_PASSWORD: userPassword,
    TICKETING_OPERATOR_PASSWORD: operatorPassword,
    TICKETING_DB_URL: `jdbc:mysql://127.0.0.1:${databasePort}/ticketing?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true`,
    TICKETING_DB_USERNAME: "ticketing",
    TICKETING_DB_PASSWORD: "ticketing",
  });
  const artifactsSafe = assertCredentialsAbsentFromArtifacts([
    { username: "user11", password: userPassword },
    { username: "user12", password: userPassword },
    { username: "user13", password: userPassword },
    { username: "operator", password: operatorPassword },
  ]);
  exitCode = test.status ?? 1;
  if (!artifactsSafe) exitCode = 1;
  if (exitCode === 0) {
    removeTestArtifacts();
  }
}
finally {
  removeOwnedContainer(containerId);
}

process.exit(exitCode);
