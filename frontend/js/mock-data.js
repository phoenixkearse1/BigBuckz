export const mockUsers = [
  {
    id: 1,
    username: "test",
    firstName: "John",
    lastName: "Doe",
    email: "john.doe@bigbuckz.com",
    address: "100 Main St, Atlanta, GA",
    dateOfBirth: "1998-04-12",
    role: "ADMIN",
    accountStatus: "ACTIVE",
    profileImageUrl: "",
    failedLoginAttempts: 0,
    passwordExpiresAt: "2027-10-29",
    suspensionStart: null,
    suspensionEnd: null,
    createdAt: "2026-10-01"
  },
  {
    id: 2,
    username: "sconnor1026",
    firstName: "Sarah",
    lastName: "Connor",
    email: "sarah.connor@bigbuckz.com",
    address: "45 Lake Dr, Marietta, GA",
    dateOfBirth: "1996-01-30",
    role: "ACCOUNTANT",
    accountStatus: "ACTIVE",
    profileImageUrl: "",
    failedLoginAttempts: 0,
    passwordExpiresAt: "2026-10-03",
    suspensionStart: null,
    suspensionEnd: null,
    createdAt: "2026-09-20"
  },
  {
    id: 3,
    username: "mvance0926",
    firstName: "Michael",
    lastName: "Vance",
    email: "m.vance@bigbuckz.com",
    address: "22 Pine Way, Kennesaw, GA",
    dateOfBirth: "1992-08-17",
    role: "MANAGER",
    accountStatus: "SUSPENDED",
    profileImageUrl: "",
    failedLoginAttempts: 3,
    passwordExpiresAt: "2026-09-30",
    suspensionStart: "2026-09-28",
    suspensionEnd: "2026-10-08",
    createdAt: "2026-09-15"
  },
  {
    id: 4,
    username: "dmiller0826",
    firstName: "David",
    lastName: "Miller",
    email: "david.miller@bigbuckz.com",
    address: "78 Oak Ave, Smyrna, GA",
    dateOfBirth: "1990-05-11",
    role: "ACCOUNTANT",
    accountStatus: "INACTIVE",
    profileImageUrl: "",
    failedLoginAttempts: 0,
    passwordExpiresAt: "2026-11-01",
    suspensionStart: null,
    suspensionEnd: null,
    createdAt: "2026-08-22"
  }
];

export const mockRequests = [
  {
    id: 101,
    firstName: "Emily",
    lastName: "Rogers",
    email: "emily.rogers@company.com",
    address: "12 Peach St, Atlanta, GA",
    dateOfBirth: "1999-07-02",
    requestStatus: "PENDING",
    createdAt: "2026-09-30"
  },
  {
    id: 102,
    firstName: "Noah",
    lastName: "Williams",
    email: "noah.williams@company.com",
    address: "88 North Ave, Atlanta, GA",
    dateOfBirth: "1997-12-22",
    requestStatus: "PENDING",
    createdAt: "2026-10-01"
  }
];

export const mockSecurityQuestions = [
  { id: 1, question: "What was the name of your first pet?" },
  { id: 2, question: "What city were you born in?" },
  { id: 3, question: "What was the name of your elementary school?" }
];
