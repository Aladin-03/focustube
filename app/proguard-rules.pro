# Keep default rules for now. Library-specific rules are added with each library.

# Navigation finds enum route arguments by their full class name (Route.Settings, Route.KeyGuide
# take an ApiKey), so R8 must not rename or remove these enums.
-keep enum dev.aladins.focustube.domain.model.ApiKey { *; }
