from pydantic_settings import BaseSettings


class Settings(BaseSettings):
    """환경 변수에서 읽는 설정. 이름은 백엔드와 같은 DB_* 를 쓴다."""

    db_host: str = "localhost"
    db_port: int = 5432
    db_name: str = "dumm2"
    db_username: str
    db_password: str

    def connection_kwargs(self) -> dict[str, object]:
        return {
            "host": self.db_host,
            "port": self.db_port,
            "dbname": self.db_name,
            "user": self.db_username,
            "password": self.db_password,
            "connect_timeout": 3,
        }
