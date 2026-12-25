from fastapi import APIRouter

router = APIRouter(tags=["service"])


@router.get("/health", summary="The process is running")
async def health() -> dict[str, str]:
    return {"status": "ok"}
