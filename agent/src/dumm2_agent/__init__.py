import uvicorn


def main() -> None:
    uvicorn.run("dumm2_agent.app:app", host="0.0.0.0", port=8000)
