"""테스트용 PostgreSQL. 백엔드의 Flyway 파일을 같은 순서로 적용해 실제 MES 스키마로 테스트한다."""

import re
from collections.abc import Callable, Iterator
from datetime import UTC, datetime
from pathlib import Path

import psycopg
import pytest
from testcontainers.community.postgres import PostgresContainer

DB_DIR = Path(__file__).resolve().parents[2] / "backend/src/main/resources/db"

type Connect = Callable[[], psycopg.Connection]


def flyway_order(include_sample: bool) -> list[Path]:
    """Flyway와 같은 순서: 버전 마이그레이션(V) → 반복 마이그레이션(R__, 이름순) → afterMigrate 콜백."""
    versioned = sorted(
        DB_DIR.glob("migration/V*__*.sql"),
        key=lambda path: int(re.match(r"V(\d+)__", path.name)[1]),
    )
    files = versioned + sorted(DB_DIR.glob("migration/R__*.sql"))
    if include_sample:
        files += sorted(DB_DIR.glob("sample/afterMigrate*.sql"))
    return files


@pytest.fixture(scope="session")
def postgres() -> Iterator[PostgresContainer]:
    with PostgresContainer("postgres:19-alpine", driver=None) as container:
        yield container


def _create_database(container: PostgresContainer, name: str, include_sample: bool) -> Connect:
    kwargs = {
        "host": container.get_container_host_ip(),
        "port": container.get_exposed_port(5432),
        "user": container.username,
        "password": container.password,
    }
    with psycopg.connect(**kwargs, dbname=container.dbname, autocommit=True) as admin:
        admin.execute(f'CREATE DATABASE "{name}"')
    with psycopg.connect(**kwargs, dbname=name) as conn:
        for path in flyway_order(include_sample):
            conn.execute(path.read_text())
    return lambda: psycopg.connect(**kwargs, dbname=name)


@pytest.fixture(scope="session")
def sample_db(postgres: PostgresContainer) -> Connect:
    """demo 프로필과 같은 샘플 이력(셀 672개)이 들어 있는 DB."""
    return _create_database(postgres, "sample", include_sample=True)


@pytest.fixture(scope="session")
def empty_db(postgres: PostgresContainer) -> Connect:
    return _create_database(postgres, "empty", include_sample=False)


@pytest.fixture
def today() -> datetime:
    """샘플 이력의 기준 시각(오늘 0시, UTC). 샘플 SQL이 date_trunc('day', now())로 같은 값을 쓴다."""
    return datetime.now(UTC).replace(hour=0, minute=0, second=0, microsecond=0)
