import bcrypt from "bcryptjs";
import jwt from "jsonwebtoken";
import { Request, Response, NextFunction } from "express";
import { loadDB, saveDB, User, UserRole } from "./db.js";

const JWT_SECRET = process.env.JWT_SECRET || "aegisai-mvp-security-jwt-secret-key-2026";
const JWT_REFRESH_SECRET = process.env.JWT_REFRESH_SECRET || "aegisai-mvp-refresh-secret-jwt-key";

export interface TokenPayload {
  userId: string;
  email: string;
  role: UserRole;
  tenantId: string;
}

export interface AuthenticatedRequest extends Request {
  user?: TokenPayload;
}

export function generateAccessToken(user: User): string {
  const payload: TokenPayload = {
    userId: user.id,
    email: user.email,
    role: user.role,
    tenantId: user.tenantId
  };
  return jwt.sign(payload, JWT_SECRET, { expiresIn: "2h" });
}

export function generateRefreshToken(user: User): string {
  const payload = { userId: user.id };
  return jwt.sign(payload, JWT_REFRESH_SECRET, { expiresIn: "7d" });
}

// Authentication middleware
export function authenticateToken(req: AuthenticatedRequest, res: Response, next: NextFunction) {
  const authHeader = req.headers["authorization"];
  const token = authHeader && authHeader.split(" ")[1];

  if (!token) {
    return res.status(401).json({ message: "Authentication token required" });
  }

  jwt.verify(token, JWT_SECRET, (err, decoded) => {
    if (err) {
      return res.status(403).json({ message: "Invalid or expired access token" });
    }
    req.user = decoded as TokenPayload;
    next();
  });
}

// Role Authorization middleware
export function requireRole(roles: UserRole[]) {
  return (req: AuthenticatedRequest, res: Response, next: NextFunction) => {
    if (!req.user) {
      return res.status(401).json({ message: "Unauthorized" });
    }
    if (!roles.includes(req.user.role)) {
      return res.status(403).json({ message: "Forbidden: Insufficient privileges" });
    }
    next();
  };
}
