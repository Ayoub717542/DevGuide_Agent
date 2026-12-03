import { initializePaddle } from "@paddle/paddle-js";
import axiosApi from "./axiosApi";

let paddlePromise = null;
let onPaid = () => {};

function loadPaddle() {
  const token = import.meta.env.VITE_PADDLE_CLIENT_TOKEN;
  if (!token) {
    return Promise.reject(new Error("Checkout is not set up yet."));
  }
  paddlePromise ??= initializePaddle({
    environment: import.meta.env.VITE_PADDLE_ENV || "sandbox",
    token,
    checkout: {
      settings: {
        theme: "dark",
        variant: "one-page",
        showAddDiscounts: false,
        showAddTaxId: false,
      },
    },
    eventCallback: (event) => {
      if (event.name === "checkout.completed") onPaid();
    },
  }).catch((error) => {
    paddlePromise = null;
    throw error;
  });
  return paddlePromise;
}

export const cancelSubscription = () => axiosApi.post("/api/paddle/cancel");

export async function openCheckout(paid) {
  const { data } = await axiosApi.post("/api/paddle/checkout");
  const paddle = await loadPaddle();
  if (!paddle) {
    paddlePromise = null;
    throw new Error("Could not load the checkout. Please try again.");
  }
  onPaid = paid;
  paddle.Checkout.open({ transactionId: data.transactionId });
}
