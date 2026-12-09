import * as d3 from 'd3';

interface FinancialChartOverlayOptions<Datum, Parent extends d3.BaseType, ParentDatum> {
  g: d3.Selection<SVGGElement, Datum, Parent, ParentDatum>;
  innerWidth: number;
  innerHeight: number;
  marginLeft: number;
  svgRef: { readonly value: SVGSVGElement | null };
  showAt: (position: { clientX: number; clientY: number; mouseX: number }) => void;
  pointerLeave: () => void;
}

/** Owns pointer event wiring only; callers retain snapping, drawing and keyboard readout. */
export function drawFinancialChartOverlay<Datum, Parent extends d3.BaseType, ParentDatum>({
  g,
  innerWidth,
  innerHeight,
  marginLeft,
  svgRef,
  showAt,
  pointerLeave,
}: FinancialChartOverlayOptions<Datum, Parent, ParentDatum>) {
  return g
    .append('rect')
    .attr('width', innerWidth)
    .attr('height', innerHeight)
    .attr('fill', 'transparent')
    .style('cursor', 'crosshair')
    .on('mousemove', (event: MouseEvent) => {
      const [mx] = d3.pointer(event);
      showAt({ clientX: event.clientX, clientY: event.clientY, mouseX: mx });
    })
    .on('mouseleave', pointerLeave)
    .on('touchstart touchmove', (event: TouchEvent) => {
      const touch = event.touches[0];
      if (!touch || event.touches.length !== 1) {
        pointerLeave();
        return;
      }
      event.preventDefault();
      const [tx] = d3.pointer(touch, svgRef.value!);
      showAt({ clientX: touch.clientX, clientY: touch.clientY, mouseX: tx - marginLeft });
    })
    .on('touchend touchcancel', pointerLeave);
}
